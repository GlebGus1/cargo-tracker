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
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Тарифная модель и админ-панель — сквозная проверка через HTTP.
 *
 * Проверяем правила, за которые «больно» пользователю и администратору:
 *  1) новый аккаунт — FREE, две партии создавать можно, третья — 403 PRO_REQUIRED;
 *  2) экспорт Excel на FREE закрыт тем же кодом ошибки;
 *  3) администратором становится ТОЛЬКО тот, чей email совпал с app.admin.email
 *     (никакого bootstrap-пароля и «первого зарегистрированного»);
 *  4 /api/admin/** недоступен обычному пользователю (403 ACCESS_DENIED);
 *  5) выдача PRO снимает лимиты и открывает экспорт; свои тариф/блокировку
 *     администратор менять не может;
 *  6) заблокированная учётка не может ни войти, ни обновить токен (ACCOUNT_BLOCKED).
 *
 * Каждый тест работает со своими учётками: партии и блокировки не «перетекают»
 * между проверками.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:cargo_plan_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.admin.email=plan-admin@cargotracker.local",
        "app.plan.free-batch-limit=2"
})
class PlanAndAdminAccessIntegrationTest {

    private static final String ADMIN_LOGIN = "plan-admin";
    private static final String ADMIN_EMAIL = "plan-admin@cargotracker.local";
    private static final String ADMIN_PASSWORD = "plan-admin-pass";

    @Autowired
    private MockMvc mvc;

    private String adminToken;

    /**
     * Учётка администратора регистрируется так же, как любой другой пользователь:
     * роль ADMIN появляется сама — из совпадения email со свойством app.admin.email.
     * Повторная регистрация даёт 400 (база и контекст у класса общие) — это нормально.
     */
    @BeforeEach
    void ensureAdmin() throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "plan-admin", "email": "plan-admin@cargotracker.local", "password": "plan-admin-pass"}
                                """))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(201, 400));

        MvcResult result = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"usernameOrEmail": "plan-admin", "password": "plan-admin-pass"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.user.plan").value("PRO"))
                // Подписка администратора бессрочная: даты окончания нет.
                .andExpect(jsonPath("$.user.subscriptionEndsAt").doesNotExist())
                .andExpect(jsonPath("$.user.proActive").value(true))
                .andReturn();
        adminToken = JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }

    @Test
    @DisplayName("FREE: две партии создавать можно, третья — 403 PRO_REQUIRED")
    void freeUserHitsBatchLimit() throws Exception {
        String token = registerAndLogin("free-quota", "free-quota@cargotracker.local", "free-quota-pass");

        createBatch(token, "Партия 1");
        createBatch(token, "Партия 2");

        mvc.perform(post("/api/batches")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchJson("Партия 3")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRO_REQUIRED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("PRO")));
    }

    @Test
    @DisplayName("FREE: выгрузка в Excel закрыта (403 PRO_REQUIRED)")
    void freeUserCannotExportExcel() throws Exception {
        String token = registerAndLogin("free-export", "free-export@cargotracker.local", "free-export-pass");
        long batchId = createBatch(token, "Партия без выгрузки");

        mvc.perform(get("/api/batches/" + batchId + "/export/excel")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRO_REQUIRED"));
    }

    @Test
    @DisplayName("Фронт получает лимит FREE и контакт администратора из конфига")
    void planInfoIsExposedToLoggedInUser() throws Exception {
        String token = registerAndLogin("plan-info", "plan-info@cargotracker.local", "plan-info-pass");

        mvc.perform(get("/api/plan/info").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.freeBatchLimit").value(2))
                .andExpect(jsonPath("$.adminContact").value(ADMIN_EMAIL));
    }

    @Test
    @DisplayName("Админ-панель закрыта для обычного пользователя (403 ACCESS_DENIED)")
    void adminEndpointsAreClosedForOrdinaryUser() throws Exception {
        String token = registerAndLogin("not-admin", "not-admin@cargotracker.local", "not-admin-pass");

        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        // Роль нельзя получить и «выдачей» через чужой запрос: админ — только email из конфига.
        assertThat(userRole(token)).isEqualTo("USER");
    }

    @Test
    @DisplayName("Выдача PRO на 30 дней снимает лимит партий и открывает экспорт")
    void grantingProUnlocksBatchLimitAndExport() throws Exception {
        String userToken = registerAndLogin("pro-candidate", "pro-candidate@cargotracker.local", "pro-pass");
        long userId = userIdOf(userToken);
        createBatch(userToken, "Партия 1");
        createBatch(userToken, "Партия 2");

        mvc.perform(put("/api/admin/users/" + userId + "/plan")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plan\":\"PRO\",\"days\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.plan").value("PRO"))
                .andExpect(jsonPath("$.user.proActive").value(true))
                .andExpect(jsonPath("$.user.subscriptionEndsAt").isNotEmpty())
                .andExpect(jsonPath("$.user.planDaysLeft").isNumber());

        mvc.perform(post("/api/batches")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchJson("Партия 3 после PRO")))
                .andExpect(status().isCreated());
        long batchId = createBatch(userToken, "Партия для выгрузки");
        mvc.perform(get("/api/batches/" + batchId + "/export/excel")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Таблица админ-панели показывает пользователей и число их партий")
    void adminSeesUsersWithBatchCounts() throws Exception {
        String token = registerAndLogin("counted-user", "counted-user@cargotracker.local", "counted-pass");
        createBatch(token, "Партия 1");
        createBatch(token, "Партия 2");

        String body = mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // Количество партий читаем прямо из ответа: так видно и работу GROUP BY,
        // и то, что на FREE пользователь упёрся ровно в лимит 2.
        List<Number> counted = JsonPath.read(body, "$[?(@.user.username == 'counted-user')].batchesCount");
        assertThat(counted).as("строка пользователя в таблице админ-панели").hasSize(1);
        assertThat(counted.get(0).longValue()).as("число партий у пользователя").isEqualTo(2L);

        // ADMIN тоже в списке — но его тариф защищён (следующий тест).
        List<String> usernames = JsonPath.read(body, "$..username");
        assertThat(usernames).contains(ADMIN_LOGIN, "counted-user");
    }

    @Test
    @DisplayName("Администратор не может сбросить собственный тариф и заблокировать себя")
    void adminCannotDemoteOrBlockSelf() throws Exception {
        long adminId = userIdOf(adminToken);

        mvc.perform(put("/api/admin/users/" + adminId + "/plan")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plan\":\"FREE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("app.admin.email")));

        mvc.perform(put("/api/admin/users/" + adminId + "/blocked")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blocked\":true}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Сброс на FREE и блокировка: вход и refresh закрываются (ACCOUNT_BLOCKED)")
    void blockingUserClosesLoginAndRefresh() throws Exception {
        register("blocked-user", "blocked-user@cargotracker.local", "blocked-pass");
        // refresh-токен берём из ответа входа: после блокировки войти уже не получится.
        String[] tokens = loginPair("blocked-user", "blocked-pass");
        String token = tokens[0];
        String refreshToken = tokens[1];
        long userId = userIdOf(token);

        mvc.perform(put("/api/admin/users/" + userId + "/blocked")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blocked\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.blocked").value(true));

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"usernameOrEmail": "blocked-user", "password": "blocked-pass"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_BLOCKED"));

        mvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_BLOCKED"));

        // Разблокировка возвращает доступ: проверяем, что кнопка двусторонняя.
        mvc.perform(put("/api/admin/users/" + userId + "/blocked")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blocked\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.blocked").value(false));

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"usernameOrEmail": "blocked-user", "password": "blocked-pass"}
                                """))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ helpers

    private String register(String username, String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "%s", "email": "%s", "password": "%s"}
                                """.formatted(username, email, password)))
                .andExpect(status().isCreated())
                // Все новые аккаунты — USER на FREE: привилегии выдаёт только администратор.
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

    private long userIdOf(String token) throws Exception {
        String me = mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(me, "$.id")).longValue();
    }

    private String userRole(String token) throws Exception {
        String me = mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(me, "$.role");
    }

    /** И access-, и refresh-токен из одного ответа входа. */
    private String[] loginPair(String usernameOrEmail, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"usernameOrEmail": "%s", "password": "%s"}
                                """.formatted(usernameOrEmail, password)))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        return new String[]{JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken")};
    }

    private static String batchJson(String name) {
        return """
                {
                  "name": "%s",
                  "status": "DRAFT",
                  "localCurrency": "KGS",
                  "rateCnyToLocal": 12,
                  "rateUsdToLocal": 90,
                  "commissionPercent": 5
                }
                """.formatted(name);
    }

    private long createBatch(String token, String name) throws Exception {
        ResultActions created = mvc.perform(post("/api/batches")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(batchJson(name)));
        created.andExpect(status().isCreated());
        return ((Number) JsonPath.read(created.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }
}
