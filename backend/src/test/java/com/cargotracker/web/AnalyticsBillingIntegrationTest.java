package com.cargotracker.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Аналитика, взаиморасчёты с клиентом и тарифный план — сквозная проверка через HTTP.
 *
 * Каждое создание партии меняет сводку пользователя, поэтому тест изолирован:
 * регистрируем отдельного пользователя и считаем его цифры «с нуля».
 *
 * Проверяем:
 *  1) регистрация даёт FREE без автоматического пробного PRO (бейдж в шапке фронта);
 *  2) PUT партии принимает clientCode/prepaymentLocal и считает balanceDue;
 *  3) /api/analytics/summary складывает только партии этого пользователя;
 *  4) суммы в сводке непротиворечивы: total = goods + shipping + commission + cargo,
 *     balanceDue = max(total - prepayment, 0), overpaid = max(prepayment - total, 0);
 *  5) без токена аналитика недоступна.
 *
 * Тариф здесь FREE, и администратором считается только email из app.admin.email:
 * в этом тесте он намеренно не совпадает ни с одной учёткой. Партий создаём ровно
 * две — столько и разрешено на FREE. Лимиты, экспорт и админ-панель проверяются
 * отдельно: {@code PlanAndAdminAccessIntegrationTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:cargo_analytics_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        // Email «несуществующего» администратора: ни одна тестовая учётка под него
        // не попадает, поэтому все остаются USER на тарифе FREE.
        "app.admin.email=no-admin-in-this-test@cargotracker.local",
        "app.upload-dir=target/test-uploads-analytics"
})
class AnalyticsBillingIntegrationTest {

    private static final String USER = "analytics-user";
    private static final String PASSWORD = "analytics-pass";

    @Autowired
    private MockMvc mvc;

    /**
     * Главный пользователь класса нужен всем тестам, поэтому регистрируем его
     * перед каждым тестом: повторная регистрация даёт 400 — это нормально,
     * база и контекст у класса общие.
     */
    @BeforeEach
    void ensureMainUser() throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "analytics-user", "email": "analytics@cargotracker.local", "password": "analytics-pass"}
                                """))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(201, 400));
    }

    @Test
    @DisplayName("Регистрация: новый пользователь получает FREE без пробного PRO")
    void registrationGivesFreePlanWithoutTrial() throws Exception {
        // Правило продукта: никакого автоматического PRO_TRIAL первому зарегистрированному.
        // PRO и PRO_TRIAL на срок выдаёт только администратор (PlanAndAdminAccessIntegrationTest).
        String registered = register("trial-user", "trial-user@cargotracker.local", "trial-pass");

        // Jackson с default-property-inclusion=non_null вообще не печатает null-поля:
        // у новичка нет ни срока подписки, ни остатка дней.
        assertThat(registered).as("подписки у нового пользователя нет").doesNotContain("subscriptionEndsAt");
        assertThat((Boolean) JsonPath.read(registered, "$.user.proActive")).as("доступа PRO нет").isFalse();

        String token = login("trial-user", "trial-pass");
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.plan").value("FREE"))
                .andExpect(jsonPath("$.proActive").value(false))
                // Jackson с non_null не печатает null — поля подписки просто отсутствуют.
                .andExpect(jsonPath("$.subscriptionEndsAt").doesNotExist())
                .andExpect(jsonPath("$.planDaysLeft").doesNotExist());
    }

    @Test
    @DisplayName("Партия: clientCode и предоплата сохраняются, остаток считается на сервере")
    void batchKeepsClientCodeAndCalculatesBalanceDue() throws Exception {
        String token = login(USER, PASSWORD);
        long batchId = createBatch(token, "Заказ 301", "K-301", "1500.00");

        mvc.perform(get("/api/batches/" + batchId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientCode").value("K-301"))
                .andExpect(jsonPath("$.prepaymentLocal").value(1500.0))
                .andExpect(jsonPath("$.balanceDue").isNumber());

        String before = getBatchJson(token, batchId);
        double totalBefore = numberOf(before, "$.summary.totalCost");

        // Правка партии: предоплата больше стоимости -> остаток обнуляется, переплата растёт.
        mvc.perform(put("/api/batches/" + batchId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchJson("Заказ 301", "K-301", String.valueOf(totalBefore + 500))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceDue").value(0.0));

        String after = getBatchJson(token, batchId);
        assertThat(numberOf(after, "$.summary.totalCost")).isEqualTo(totalBefore);
        assertThat(numberOf(after, "$.balanceDue")).isZero();
        assertThat(numberOf(after, "$.prepaymentLocal")).isGreaterThan(totalBefore);
    }

    @Test
    @DisplayName("Сводка аналитики: суммы по партиям пользователя и непротиворечивые формулы")
    void analyticsSummaryIsConsistent() throws Exception {
        String token = login(USER, PASSWORD);
        String before = summary(token);
        AnalyticsSnapshot initial = AnalyticsSnapshot.from(before);

        long batchId = createBatch(token, "Аналитическая партия", "K-404", "3000.00");
        long boxId = createBox(token, batchId);
        createItem(token, batchId, boxId);

        AnalyticsSnapshot after = AnalyticsSnapshot.from(summary(token));

        assertThat(after.batchesCount).isEqualTo(initial.batchesCount + 1);
        assertThat(after.itemsCount).isEqualTo(initial.itemsCount + 1);
        assertThat(after.boxesCount).isEqualTo(initial.boxesCount + 1);
        assertThat(after.packagesExpected - initial.packagesExpected).isEqualTo(7);
        assertThat(after.packagesReceived - initial.packagesReceived).isEqualTo(3);

        // Фрахт: 12 кг * 2 USD = 24 USD, курс USD->KGS 90 -> 2160 KGS в локальной валюте.
        assertThat(after.cargoCostUsd - initial.cargoCostUsd).isCloseTo(24.0, org.assertj.core.data.Offset.offset(0.01));
        assertThat(after.cargoCost - initial.cargoCost).isCloseTo(2160.0, org.assertj.core.data.Offset.offset(0.01));
        // Нетто позиции: 2 шт. * 0.01 м³ = 0.02 м³; вес нетто 2 * 3 = 6 кг.
        assertThat(after.netVolumeCbm - initial.netVolumeCbm).isCloseTo(0.02, org.assertj.core.data.Offset.offset(0.0001));
        assertThat(after.netWeightKg - initial.netWeightKg).isCloseTo(6.0, org.assertj.core.data.Offset.offset(0.001));
        assertThat(after.grossWeightKg - initial.grossWeightKg).isCloseTo(12.0, org.assertj.core.data.Offset.offset(0.001));
        assertThat(after.boxVolumeCbm - initial.boxVolumeCbm).isCloseTo(0.04, org.assertj.core.data.Offset.offset(0.0001));

        // Тот же заказ повторно (новая партия) + сверка формул внутри новой сводки.
        double goods = after.goodsCost - initial.goodsCost;
        double shipping = after.chinaShippingCost - initial.chinaShippingCost;
        double commission = after.buyerCommissionCost - initial.buyerCommissionCost;
        double cargo = after.cargoCost - initial.cargoCost;
        double total = after.totalCost - initial.totalCost;
        assertThat(total).isCloseTo(goods + shipping + commission + cargo, org.assertj.core.data.Offset.offset(0.02));
        // Комиссия байера: 5% от (закупка + доставка по Китаю), пересчитанные в локальную валюту.
        assertThat(commission).isCloseTo((goods + shipping) * 0.05, org.assertj.core.data.Offset.offset(0.02));

        assertThat(after.prepayment - initial.prepayment).isCloseTo(3000.0, org.assertj.core.data.Offset.offset(0.01));
        // balanceDue/overpaid — нелинейные (max от нуля) по каждой партии, поэтому «дельтой»
        // они не сравниваются: проверяем тождество внутри самой сводки и по новой партии.
        assertThat(after.balanceDue - after.overpaid)
                .isCloseTo(after.totalCost - after.prepayment, org.assertj.core.data.Offset.offset(0.02));

        String createdBatchJson = getBatchJson(token, batchId);
        double createdTotal = numberOf(createdBatchJson, "$.summary.totalCost");
        double createdBalance = numberOf(createdBatchJson, "$.balanceDue");
        assertThat(createdTotal).isCloseTo(total, org.assertj.core.data.Offset.offset(0.02));
        assertThat(createdBalance).isCloseTo(Math.max(0, createdTotal - 3000.0), org.assertj.core.data.Offset.offset(0.01));

        assertThat(after.currencies).containsExactly("KGS");
        assertThat(after.batchesByStatus).containsKeys("DRAFT");
    }

    @Test
    @DisplayName("Аналитика показывает только партии текущего пользователя")
    void analyticsIsScopedToCurrentUser() throws Exception {
        String first = login(USER, PASSWORD);
        String second = registerAndLogin("analytics-other", "analytics-other@cargotracker.local", "other-pass");

        mvc.perform(get("/api/analytics/summary").header("Authorization", "Bearer " + first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batchesCount").isNumber());

        AnalyticsSnapshot isolated = AnalyticsSnapshot.from(summary(second));
        assertThat(isolated.batchesCount).isZero();
        assertThat(isolated.itemsCount).isZero();
        assertThat(isolated.totalCost).isZero();
        assertThat(isolated.currencies).isEmpty();
    }

    @Test
    @DisplayName("Без токена аналитика закрыта (401)")
    void analyticsRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/analytics/summary")).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ helpers

    private String register(String username, String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "%s", "email": "%s", "password": "%s"}
                                """.formatted(username, email, password)))
                .andExpect(status().isCreated())
                // Новый аккаунт всегда USER + FREE: автоматических привилегий в системе нет.
                .andExpect(jsonPath("$.user.role").value("USER"))
                .andExpect(jsonPath("$.user.plan").value("FREE"))
                .andExpect(jsonPath("$.user.proActive").value(false))
                .andReturn();
        return result.getResponse().getContentAsString();
    }

    private String registerAndLogin(String username, String email, String password) throws Exception {
        register(username, email, password);
        return login(username, password);
    }

    private String login(String usernameOrEmail, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"usernameOrEmail": "%s", "password": "%s"}
                                """.formatted(usernameOrEmail, password)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }

    private String batchJson(String name, String clientCode, String prepayment) {
        return """
                {
                  "name": "%s",
                  "status": "DRAFT",
                  "localCurrency": "KGS",
                  "rateCnyToLocal": 12,
                  "rateUsdToLocal": 90,
                  "commissionPercent": 5,
                  "clientCode": "%s",
                  "prepaymentLocal": %s
                }
                """.formatted(name, clientCode, prepayment);
    }

    private long createBatch(String token, String name, String clientCode, String prepayment) throws Exception {
        MvcResult result = mvc.perform(post("/api/batches")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchJson(name, clientCode, prepayment)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.publicTrackingToken").isNotEmpty())
                .andReturn();
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private long createBox(String token, long batchId) throws Exception {
        MvcResult result = mvc.perform(post("/api/batches/" + batchId + "/boxes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "boxNumber": "BOX-AN-001",
                                  "grossWeightKg": 12,
                                  "tariffUsd": 2,
                                  "billingType": "BY_WEIGHT",
                                  "packingUsd": 0,
                                  "insuranceUsd": 0,
                                  "lengthCm": 50,
                                  "widthCm": 40,
                                  "heightCm": 20
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private long createItem(String token, long batchId, long boxId) throws Exception {
        MvcResult result = mvc.perform(post("/api/batches/" + batchId + "/items")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Термос",
                                  "unitPriceCny": 100,
                                  "quantity": 2,
                                  "chinaShippingCny": 20,
                                  "weightKgPerUnit": 3,
                                  "unitVolumeCbm": 0.01,
                                  "boxId": %d,
                                  "packagesExpected": 7,
                                  "packagesReceived": 3
                                }
                                """.formatted(boxId)))
                .andExpect(status().isCreated())
                .andReturn();
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private String getBatchJson(String token, long batchId) throws Exception {
        return mvc.perform(get("/api/batches/" + batchId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String summary(String token) throws Exception {
        return mvc.perform(get("/api/analytics/summary").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private static double numberOf(String json, String path) {
        return ((Number) JsonPath.read(json, path)).doubleValue();
    }

    /** Снимок сводки: поля берём из ответа, чтобы сравнивать «до/после», а не угадывать формулы. */
    private record AnalyticsSnapshot(
            long batchesCount,
            Map<String, Object> batchesByStatus,
            int itemsCount,
            int boxesCount,
            double netWeightKg,
            double grossWeightKg,
            double netVolumeCbm,
            double boxVolumeCbm,
            double goodsCost,
            double chinaShippingCost,
            double buyerCommissionCost,
            double cargoCost,
            double totalCost,
            double prepayment,
            double balanceDue,
            double overpaid,
            double cargoCostUsd,
            int packagesExpected,
            int packagesReceived,
            List<String> currencies
    ) {
        static AnalyticsSnapshot from(String json) {
            return new AnalyticsSnapshot(
                    (long) numberOf(json, "$.batchesCount"),
                    JsonPath.read(json, "$.batchesByStatus"),
                    (int) numberOf(json, "$.itemsCount"),
                    (int) numberOf(json, "$.boxesCount"),
                    numberOf(json, "$.netWeightKg"),
                    numberOf(json, "$.grossWeightKg"),
                    numberOf(json, "$.netVolumeCbm"),
                    numberOf(json, "$.boxVolumeCbm"),
                    numberOf(json, "$.goodsCost"),
                    numberOf(json, "$.chinaShippingCost"),
                    numberOf(json, "$.buyerCommissionCost"),
                    numberOf(json, "$.cargoCost"),
                    numberOf(json, "$.totalCost"),
                    numberOf(json, "$.prepayment"),
                    numberOf(json, "$.balanceDue"),
                    numberOf(json, "$.overpaid"),
                    numberOf(json, "$.cargoCostUsd"),
                    (int) numberOf(json, "$.packagesExpected"),
                    (int) numberOf(json, "$.packagesReceived"),
                    JsonPath.read(json, "$.currencies"));
        }
    }
}
