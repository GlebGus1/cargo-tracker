package com.cargotracker.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.awt.Graphics2D;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Сквозной тест фотофиксации и публичной ссылки трекинга.
 *
 * H2 в памяти + каталог загрузок в target: рабочие данные и uploads/ не трогаем.
 *
 * Проверяем всю цепочку целиком:
 *  1) multipart-загрузка фото позиции -> файл на диске и URL в ответе;
 *  2) широкое фото (1000 px) сжимается до 800 px и отдаётся как JPEG;
 *  3) GET /api/files/** доступен без токена (иначе <img> в браузере не работает);
 *  4) /api/public/track/{token} отдаёт только безопасные поля — без курсов и закупок;
 *  5) чужая позиция недоступна (404), а удаление фото стирает файл с диска.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:cargo_photos_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.admin.email=photo-test@cargotracker.local",
        "app.upload-dir=target/test-uploads-photos"
})
class PhotoAndTrackingIntegrationTest {

    private static final String ADMIN = "photo-test-admin";
    private static final String ADMIN_EMAIL = "photo-test@cargotracker.local";
    private static final String ADMIN_PASSWORD = "photo-test-pass";
    private static final String UPLOAD_DIR = "target/test-uploads-photos";

    @Autowired
    private MockMvc mvc;

    private String token;

    /**
     * Фото, публичный трекинг и экспорт Excel относятся к возможностям PRO/ADMIN,
     * а партий в тесте больше двух — потому тестовому пользователю выдаём ADMIN
     * самим совпадением email со свойством app.admin.email (никакого bootstrap-пароля).
     */
    @BeforeEach
    void loginAsAdmin() throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "%s", "email": "%s", "password": "%s"}
                                """.formatted(ADMIN, ADMIN_EMAIL, ADMIN_PASSWORD)))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(201, 400));
        token = login(ADMIN, ADMIN_PASSWORD);
    }

    @Test
    @DisplayName("Фото позиции: файл на диске, URL в ответе, сжатие до 800 px, отдача без токена")
    void uploadsPhotoAndServesItPublicly() throws Exception {
        long batchId = createBatch("Партия с фото", "K-777", "1000.00");
        long itemId = createItem(batchId);

        MvcResult uploaded = mvc.perform(multipart("/api/items/" + itemId + "/photos")
                        .file(pngFile("photo.png", 1000, 750))
                        .header("Authorization", auth()))
                .andExpect(status().isOk())
                .andReturn();

        String json = uploaded.getResponse().getContentAsString();
        List<String> urls = JsonPath.read(json, "$.photoUrls");
        assertThat(urls).hasSize(1);
        String url = urls.get(0);
        assertThat(url).startsWith("/api/files/batches/" + batchId + "/");
        assertThat(url).endsWith(".jpg");
        assertThat((Number) JsonPath.read(json, "$.packagesReceived")).isEqualTo(2);
        assertThat((Number) JsonPath.read(json, "$.packagesExpected")).isEqualTo(5);

        // Файл действительно лежит в указанном каталоге (а не «в памяти ответа»).
        String storedName = url.substring(url.lastIndexOf('/') + 1);
        Path onDisk = Paths.get(UPLOAD_DIR, "batches", String.valueOf(batchId), storedName);
        assertThat(onDisk).as("файл на диске").isRegularFile();
        assertThat(onDisk).as("путь внутри хранилища").startsWith(Paths.get(UPLOAD_DIR));

        // Статика отдаётся без Authorization: иначе картинка в <img src> не загрузится.
        byte[] served = mvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.IMAGE_JPEG))
                .andReturn().getResponse().getContentAsByteArray();

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(served));
        assertThat(image.getWidth()).as("ширина после сжатия").isEqualTo(800);
        assertThat(image.getHeight()).as("высота после сжатия").isEqualTo(600);
    }

    @Test
    @DisplayName("Не-картинка в поле фото отклоняется с понятной ошибкой")
    void rejectsNonImageUpload() throws Exception {
        long batchId = createBatch("Партия без фото", null, null);
        long itemId = createItem(batchId);

        MockMultipartFile notAnImage = new MockMultipartFile("file", "vesy.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "table".getBytes());

        mvc.perform(multipart("/api/items/" + itemId + "/photos")
                        .file(notAnImage)
                        .header("Authorization", auth()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Можно загружать только изображения")));
    }

    @Test
    @DisplayName("Публичная ссылка трекинга: только безопасные поля, без курсов и закупок")
    void publicTrackExposesOnlySafeFields() throws Exception {
        long batchId = createBatch("Заказ клиента", "K-204", "500.00");
        long itemId = createItem(batchId);
        mvc.perform(multipart("/api/items/" + itemId + "/photos")
                        .file(pngFile("tovar.png", 900, 600))
                        .header("Authorization", auth()))
                .andExpect(status().isOk());

        String trackingToken = JsonPath.read(getBatchJson(batchId), "$.publicTrackingToken");
        assertThat(trackingToken).hasSize(32);

        // Никакого Authorization — страница же открывается клиентом «по ссылке».
        MvcResult result = mvc.perform(get("/api/public/track/" + trackingToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientCode").value("K-204"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.items[0].packagesExpected").value(5))
                .andExpect(jsonPath("$.items[0].packagesReceived").value(2))
                .andExpect(jsonPath("$.items[0].photoUrls", hasSize(1)))
                .andExpect(jsonPath("$.totals.packagesExpected").value(5))
                .andExpect(jsonPath("$.payment.currency").value("KGS"))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body)
                .as("в публичном ответе не должно быть закупок, курсов и логина")
                .doesNotContain("unitPriceCny")
                .doesNotContain("rateCnyToLocal")
                .doesNotContain("rateUsdToLocal")
                .doesNotContain("commissionPercent")
                .doesNotContain("buyerCommission")
                .doesNotContain("username")
                .doesNotContain("\"email\"");
    }

    @Test
    @DisplayName("Несуществующий и слишком короткий токен дают 404, а не 500")
    void unknownTrackingTokenIsNotFound() throws Exception {
        mvc.perform(get("/api/public/track/000000000000000000000000000000ff"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Ссылка трекинга не найдена")));

        mvc.perform(get("/api/public/track/short"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Удаление фото стирает и запись, и файл на диске")
    void deletingPhotoRemovesFileFromDisk() throws Exception {
        long batchId = createBatch("Партия для удаления фото", null, null);
        long itemId = createItem(batchId);

        mvc.perform(multipart("/api/items/" + itemId + "/photos")
                        .file(pngFile("photo.png", 700, 500))
                        .header("Authorization", auth()))
                .andExpect(status().isOk());
        String url = JsonPath.read(getItemJson(batchId), "$[0].photoUrls[0]");

        mvc.perform(delete("/api/items/" + itemId + "/photos")
                        .header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photoUrls").isEmpty());

        mvc.perform(get(url)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Чужая позиция фото не отдаётся и не принимает загрузку")
    void foreignUserCannotTouchSomeoneElsesPhoto() throws Exception {
        long batchId = createBatch("Чужая партия", null, null);
        long itemId = createItem(batchId);
        String trackingToken = JsonPath.read(getBatchJson(batchId), "$.publicTrackingToken");

        register("photo-outsider", "photo-outsider@cargotracker.local", "outsider-pass");
        String outsiderToken = login("photo-outsider", "outsider-pass");

        mvc.perform(multipart("/api/items/" + itemId + "/photos")
                        .file(pngFile("spying.png", 400, 300))
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/batches/" + batchId + "/items")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isNotFound());

        // Публичная ссылка при этом работает: токен — и есть право просмотра.
        mvc.perform(get("/api/public/track/" + trackingToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Экспорт партии в Excel с фото: миниатюра попадает в лист товаров")
    void exportEmbedsPhotoThumbnail() throws Exception {
        long batchId = createBatch("Партия с фото для Excel", "K-900", null);
        long itemId = createItem(batchId);
        mvc.perform(multipart("/api/items/" + itemId + "/photos")
                        .file(pngFile("vesy.jpg", 1200, 800))
                        .header("Authorization", auth()))
                .andExpect(status().isOk());

        MvcResult export = mvc.perform(get("/api/batches/" + batchId + "/export/excel")
                        .param("lang", "ru")
                        .header("Authorization", auth()))
                .andExpect(status().isOk())
                .andReturn();

        try (org.apache.poi.ss.usermodel.Workbook workbook =
                     org.apache.poi.ss.usermodel.WorkbookFactory.create(
                             new ByteArrayInputStream(export.getResponse().getContentAsByteArray()))) {
            org.apache.poi.ss.usermodel.Sheet items = workbook.getSheet("Товары");
            assertThat(items).isNotNull();
            assertThat(items.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Фото / 照片");
            assertThat(items.getRow(1).getCell(4).getStringCellValue()).isEqualTo("2/5");
            assertThat(items.getRow(1).getHeightInPoints()).as("строка под миниатюру").isGreaterThanOrEqualTo(80f);
            assertThat(workbook.getAllPictures()).hasSizeGreaterThanOrEqualTo(1);
        } catch (IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }

    // ------------------------------------------------------------------ helpers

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

    private void register(String username, String email, String password) throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "%s", "email": "%s", "password": "%s"}
                                """.formatted(username, email, password)))
                .andExpect(status().isCreated());
    }

    private long createBatch(String name, String clientCode, String prepayment) throws Exception {
        String clientPart = clientCode == null ? "" : "\"clientCode\": \"" + clientCode + "\",";
        String prepaymentPart = prepayment == null ? "" : "\"prepaymentLocal\": " + prepayment + ",";
        ResultActions created = mvc.perform(post("/api/batches")
                .header("Authorization", auth())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          %s%s
                          "name": "%s",
                          "status": "DRAFT",
                          "localCurrency": "KGS",
                          "rateCnyToLocal": 11.5,
                          "rateUsdToLocal": 87,
                          "commissionPercent": 5
                        }
                        """.formatted(clientPart, prepaymentPart, name)));
        created = created
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.publicTrackingToken").isNotEmpty());
        // null поля Jackson не печатает вовсе (default-property-inclusion=non_null).
        created = clientCode == null
                ? created.andExpect(jsonPath("$.clientCode").doesNotExist())
                : created.andExpect(jsonPath("$.clientCode").value(clientCode));
        return ((Number) JsonPath.read(created.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private long createItem(long batchId) throws Exception {
        MvcResult result = mvc.perform(post("/api/batches/" + batchId + "/items")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Термос 500 мл",
                                  "unitPriceCny": 35,
                                  "quantity": 4,
                                  "chinaShippingCny": 12,
                                  "weightKgPerUnit": 0.45,
                                  "unitVolumeCbm": 0.002,
                                  "packagesExpected": 5,
                                  "packagesReceived": 2
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.packagesExpected").value(5))
                .andReturn();
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private String getBatchJson(long batchId) throws Exception {
        return mvc.perform(get("/api/batches/" + batchId).header("Authorization", auth()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String getItemJson(long batchId) throws Exception {
        return mvc.perform(get("/api/batches/" + batchId + "/items").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** Настоящая картинка нужного размера: проверяем и сжатие, и вставку в Excel. */
    private MockMultipartFile pngFile(String name, int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(java.awt.Color.DARK_GRAY);
        g.fillRect(0, 0, width / 2, height);
        g.dispose();
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            ImageIO.write(image, "png", buffer);
            return new MockMultipartFile("file", name, "image/png", buffer.toByteArray());
        } catch (IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }

    private String auth() {
        return "Bearer " + token;
    }
}
