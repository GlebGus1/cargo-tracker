package com.cargotracker.web;

import com.jayway.jsonpath.JsonPath;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Сквозной тест «партия → коробка с габаритами → позиции → пересчёт → экспорт».
 *
 * База — H2 в памяти (MODE=MySQL), чтобы не трогать рабочую cargo_tracker_db:
 * сущности, DDL и SQL-проекции при этом работают как настоящие.
 *
 * Что проверяем:
 *  1) объём считается из габаритов (50×40×30 см = 0.06 м³), плотность = 200 кг/м³;
 *  2) тариф BY_VOLUME считает фрахт за объём, а стоимость коробки делится
 *     между позициями пропорционально их чистому объёму;
 *  3) старое имя поля tariffPerKgUsd принимается как раньше (обратная совместимость);
 *  4) при правке габаритов объём пересчитывается;
 *  5) экспорт в Excel подписывает листы и колонки на языке из ?lang=.
 *
 * Экспорт и больше двух партий доступны нашему тестовому пользователю, потому что
 * его email совпадает с app.admin.email — то есть это ADMIN с бессрочным PRO.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:cargo_volume_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.admin.email=volume-test@cargotracker.local"
})
class CargoFlowVolumeBillingIntegrationTest {

    private static final String ADMIN = "volume-test-admin";
    private static final String ADMIN_PASSWORD = "volume-test-pass";

    @Autowired
    private MockMvc mvc;

    private String token;

    /**
     * Роль ADMIN в этом тесте даёт совпадение email со свойством app.admin.email:
     * регистрируем учётку (повторная регистрация вернёт 400 — это нормально),
     * входим, и пользователь сразу получает ADMIN + бессрочный PRO.
     * Поэтому лимит FREE на 2 партии этому тесту не мешает, а экспорт Excel разрешён.
     */
    @BeforeEach
    void loginAsAdmin() throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "volume-test-admin", "email": "volume-test@cargotracker.local", "password": "volume-test-pass"}
                                """))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(201, 400));

        MvcResult result = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"usernameOrEmail": "%s", "password": "%s"}
                                """.formatted(ADMIN, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.user.plan").value("PRO"))
                .andReturn();
        token = JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
        assertThat(token).isNotBlank();
    }

    @Test
    void calculatesVolumeFromDimensionsAndSplitsCargoByVolume() throws Exception {
        long batchId = createBatch("Объёмная партия");

        // 50×40×30 см = 0.06 м³, вес брутто 12 кг -> плотность 200 кг/м³ (груз тяжёлый, не объёмный).
        // Фрахт BY_VOLUME: 0.06 * 45 = 2.70 USD; упаковка 10 + страховка 5 -> 17.70 USD за коробку.
        MvcResult boxResult = createBox(batchId, """
                {
                  "boxNumber": "BOX-VOL-001",
                  "grossWeightKg": 12,
                  "tariffUsd": 45,
                  "billingType": "BY_VOLUME",
                  "packingUsd": 10,
                  "insuranceUsd": 5,
                  "lengthCm": 50,
                  "widthCm": 40,
                  "heightCm": 30
                }
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.volumeCbm").value(0.06))
                .andExpect(jsonPath("$.densityKgPerCbm").value(200.0))
                .andExpect(jsonPath("$.bulkyCargo").value(false))
                .andExpect(jsonPath("$.billingType").value("BY_VOLUME"))
                .andExpect(jsonPath("$.cargoCostUsd").value(17.7))
                .andExpect(jsonPath("$.cargoCostLocal").value(1539.9))
                .andReturn();
        long boxId = idOf(boxResult);

        // Две позиции: 2 шт. по 0.02 м³ (0.04 м³) и 1 шт. по 0.01 м³ (0.01 м³) — база 0.05 м³.
        long itemA = createItem(batchId, """
                {
                  "name": "Объёмный товар",
                  "unitPriceCny": 100,
                  "quantity": 2,
                  "chinaShippingCny": 0,
                  "weightKgPerUnit": 3,
                  "unitVolumeCbm": 0.02,
                  "boxId": %d
                }
                """.formatted(boxId));
        long itemB = createItem(batchId, """
                {
                  "name": "Компактный товар",
                  "unitPriceCny": 50,
                  "quantity": 1,
                  "chinaShippingCny": 0,
                  "weightKgPerUnit": 2,
                  "unitVolumeCbm": 0.01,
                  "boxId": %d
                }
                """.formatted(boxId));

        // 17.70 USD * 87 = 1539.90 локальных; деление по объёму: 0.04/0.05 и 0.01/0.05.
        String itemsJson = mvc.perform(get("/api/batches/" + batchId + "/items").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(readDecimal(itemsJson, "$[?(@.id == " + itemA + ")].netVolumeCbm")).containsExactly(0.04);
        assertThat(readDecimal(itemsJson, "$[?(@.id == " + itemA + ")].unitVolumeCbm")).containsExactly(0.02);
        assertThat(readDecimal(itemsJson, "$[?(@.id == " + itemA + ")].netWeightKg")).containsExactly(6.0);
        assertThat(readDecimal(itemsJson, "$[?(@.id == " + itemB + ")].netVolumeCbm")).containsExactly(0.01);
        // Доля A = 1539.90 * 0.8 = 1231.92 (по 615.96 на штуку), доля B = 307.98.
        assertThat(readDecimal(itemsJson, "$[?(@.id == " + itemA + ")].cargoCostPerUnitLocal")).containsExactly(615.96);
        assertThat(readDecimal(itemsJson, "$[?(@.id == " + itemB + ")].cargoCostPerUnitLocal")).containsExactly(307.98);

        mvc.perform(get("/api/batches/" + batchId).header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.netVolumeCbm").value(0.05))
                .andExpect(jsonPath("$.summary.boxVolumeCbm").value(0.06))
                .andExpect(jsonPath("$.summary.netWeightKg").value(8.0))
                .andExpect(jsonPath("$.summary.grossWeightKg").value(12.0))
                .andExpect(jsonPath("$.summary.cargoCost").value(1539.9));
    }

    @Test
    void legacyTariffFieldNameIsStillAccepted() throws Exception {
        long batchId = createBatch("Старый тариф");

        // Старый клиент присылает только tariffPerKgUsd и ничего не знает про billingType.
        createBox(batchId, """
                {
                  "boxNumber": "BOX-OLD-001",
                  "grossWeightKg": 10,
                  "tariffPerKgUsd": 6,
                  "packingUsd": 0,
                  "insuranceUsd": 0
                }
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tariffUsd").value(6.0))
                .andExpect(jsonPath("$.tariffPerKgUsd").value(6.0))
                .andExpect(jsonPath("$.billingType").value("BY_WEIGHT"))
                // BY_WEIGHT: 10 кг * 6 USD = 60 USD.
                .andExpect(jsonPath("$.cargoCostUsd").value(60.0))
                .andExpect(jsonPath("$.volumeCbm").value(0.0))
                .andExpect(jsonPath("$.densityKgPerCbm").value(0.0))
                .andExpect(jsonPath("$.bulkyCargo").value(false));
    }

    @Test
    void marksBulkyCargoWhenDensityIsLow() throws Exception {
        long batchId = createBatch("Негабарит");

        // 100×80×60 см = 0.48 м³ при 12 кг -> 25 кг/м³: лёгкий и объёмный груз.
        createBox(batchId, """
                {
                  "boxNumber": "BOX-BULKY-001",
                  "grossWeightKg": 12,
                  "tariffUsd": 40,
                  "billingType": "BY_VOLUME",
                  "packingUsd": 0,
                  "insuranceUsd": 0,
                  "lengthCm": 100,
                  "widthCm": 80,
                  "heightCm": 60
                }
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.volumeCbm").value(0.48))
                .andExpect(jsonPath("$.densityKgPerCbm").value(25.0))
                .andExpect(jsonPath("$.bulkyCargo").value(true))
                .andExpect(jsonPath("$.cargoCostUsd").value(19.2));
    }

    @Test
    void manualVolumeIsUsedWhenDimensionsAreMissing() throws Exception {
        long batchId = createBatch("Ручной объём");

        createBox(batchId, """
                {
                  "boxNumber": "BOX-MANUAL-001",
                  "grossWeightKg": 20,
                  "tariffUsd": 30,
                  "billingType": "BY_VOLUME",
                  "packingUsd": 0,
                  "insuranceUsd": 0,
                  "volumeCbm": 0.5
                }
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.volumeCbm").value(0.5))
                .andExpect(jsonPath("$.densityKgPerCbm").value(40.0))
                .andExpect(jsonPath("$.cargoCostUsd").value(15.0));
    }

    @Test
    void recalculatesVolumeWhenDimensionsAreEdited() throws Exception {
        long batchId = createBatch("Правка габаритов");

        MvcResult created = createBox(batchId, """
                {
                  "boxNumber": "BOX-EDIT-001",
                  "grossWeightKg": 30,
                  "tariffUsd": 2,
                  "billingType": "BY_WEIGHT",
                  "packingUsd": 0,
                  "insuranceUsd": 0,
                  "lengthCm": 60,
                  "widthCm": 50,
                  "heightCm": 40
                }
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.volumeCbm").value(0.12))
                .andReturn();
        long boxId = idOf(created);

        // Габариты стали больше — объём обязан пересчитаться: 0.12 -> 0.24 м³.
        mvc.perform(put("/api/boxes/" + boxId)
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "boxNumber": "BOX-EDIT-001",
                                  "grossWeightKg": 30,
                                  "tariffUsd": 2,
                                  "billingType": "BY_WEIGHT",
                                  "packingUsd": 0,
                                  "insuranceUsd": 0,
                                  "lengthCm": 80,
                                  "widthCm": 60,
                                  "heightCm": 50
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.volumeCbm").value(0.24))
                .andExpect(jsonPath("$.densityKgPerCbm").value(125.0))
                .andExpect(jsonPath("$.cargoCostUsd").value(60.0));
    }

    @Test
    void exportUsesLanguageFromRequestParam() throws Exception {
        long batchId = createBatch("Партия 中文");
        createBox(batchId, """
                {
                  "boxNumber": "BOX-EXP-001",
                  "grossWeightKg": 12,
                  "tariffUsd": 45,
                  "billingType": "BY_VOLUME",
                  "packingUsd": 10,
                  "insuranceUsd": 5,
                  "lengthCm": 50,
                  "widthCm": 40,
                  "heightCm": 30
                }
                """);

        MvcResult zh = mvc.perform(get("/api/batches/" + batchId + "/export/excel")
                        .param("lang", "zh")
                        .header("Authorization", auth()))
                .andExpect(status().isOk())
                // Имя файла с иероглифами не должно превратиться в «?????» — кодируем по RFC 5987.
                .andExpect(header().string("Content-Disposition", containsString("UTF-8''")))
                .andReturn();

        try (Workbook workbook = openWorkbook(zh)) {
            assertThat(workbook.getSheetName(2)).isEqualTo("货箱");
            List<String> headers = headerValues(workbook.getSheetAt(2).getRow(0));
            assertThat(headers).contains("计费方式", "体积, 立方米", "密度, 公斤/立方米");
        }

        MvcResult en = mvc.perform(get("/api/batches/" + batchId + "/export")
                        .param("lang", "en")
                        .header("Authorization", auth()))
                .andExpect(status().isOk())
                .andReturn();

        try (Workbook workbook = openWorkbook(en)) {
            assertThat(workbook.getSheetName(0)).isEqualTo("Batch");
            assertThat(workbook.getSheetName(1)).isEqualTo("Items");
            assertThat(workbook.getSheetName(2)).isEqualTo("Boxes");
            assertThat(headerValues(workbook.getSheetAt(2).getRow(0)))
                    .contains("Billing", "Volume, m³", "Density, kg/m³");
        }
    }

    private long createBatch(String name) throws Exception {
        MvcResult result = mvc.perform(post("/api/batches")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "status": "DRAFT",
                                  "localCurrency": "KGS",
                                  "rateCnyToLocal": 11.5,
                                  "rateUsdToLocal": 87,
                                  "commissionPercent": 5
                                }
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        return idOf(result);
    }

    private ResultActions createBox(long batchId, String json) throws Exception {
        return mvc.perform(post("/api/batches/" + batchId + "/boxes")
                .header("Authorization", auth())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private long createItem(long batchId, String json) throws Exception {
        MvcResult result = mvc.perform(post("/api/batches/" + batchId + "/items")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andReturn();
        return idOf(result);
    }

    private String auth() {
        return "Bearer " + token;
    }

    private static long idOf(MvcResult result) throws Exception {
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
    }

    /** Числа из JSON-массива, полученного фильтром JsonPath ($[?(...)].field). */
    private static List<Double> readDecimal(String json, String path) {
        List<?> raw = JsonPath.read(json, path);
        List<Double> values = new ArrayList<>();
        raw.forEach(value -> values.add(((Number) value).doubleValue()));
        return values;
    }

    private static Workbook openWorkbook(MvcResult result) throws Exception {
        return WorkbookFactory.create(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()));
    }

    private static List<String> headerValues(Row row) {
        List<String> values = new ArrayList<>();
        row.forEach(cell -> values.add(cell.getStringCellValue()));
        return values;
    }
}
