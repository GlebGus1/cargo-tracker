package com.cargotracker.service;

import com.cargotracker.dto.batch.CostSummaryDto;
import com.cargotracker.dto.export.ExcelFile;
import com.cargotracker.entity.BatchItem;
import com.cargotracker.entity.BillingType;
import com.cargotracker.entity.CargoBox;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.repository.CargoBoxRepository;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.service.storage.FileStorageService;
import com.cargotracker.service.storage.ImagePreprocessor;
import com.cargotracker.service.storage.StorageProperties;
import com.cargotracker.service.support.BatchAccessGuard;
import com.cargotracker.service.support.PlanAccessPolicy;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Экспорт в Excel проверяем как «чёрный ящик»: на входе язык и данные партии,
 * на выходе — заголовки колонок, сводные строки и вставленные картинки.
 * Так видно, что локализация, новые колонки (объём, плотность, тариф, фото, места)
 * действительно попадают в файл.
 *
 * Репозитории — моки, а файловое хранилище настоящее (каталог во временной папке):
 * иначе нельзя проверить, что миниатюра фото реально читается с диска и вставляется в лист.
 */
@ExtendWith(MockitoExtension.class)
class ExcelExportServiceTest {

    @TempDir
    static Path uploadDir;

    @Mock
    private PurchaseBatchRepository purchaseBatchRepository;
    @Mock
    private BatchItemRepository batchItemRepository;
    @Mock
    private CargoBoxRepository cargoBoxRepository;
    @Mock
    private BatchAccessGuard accessGuard;
    @Mock
    private CostCalculationService costCalculationService;
    @Mock
    private PlanAccessPolicy planAccessPolicy;

    private ExcelExportService service;
    private FileStorageService fileStorageService;
    private PurchaseBatch batch;
    private CargoBox box;

    @BeforeEach
    void setUp() {
        StorageProperties properties = new StorageProperties(uploadDir.toString(), 800, 10_485_760L, 12);
        fileStorageService = new FileStorageService(properties, new ImagePreprocessor(properties));
        service = new ExcelExportService(purchaseBatchRepository, batchItemRepository,
                cargoBoxRepository, accessGuard, costCalculationService, fileStorageService, planAccessPolicy);

        batch = PurchaseBatch.builder()
                .id(1L).name("Партия 中文 №7").localCurrency("RUB")
                .rateCnyToLocal(new BigDecimal("12.000000"))
                .rateUsdToLocal(new BigDecimal("100.000000"))
                .commissionPercent(new BigDecimal("5.0000"))
                .clientCode("K-104")
                .prepaymentLocal(new BigDecimal("1500.00"))
                .build();

        box = CargoBox.builder()
                .id(10L).boxNumber("CARGO-001")
                .grossWeightKg(new BigDecimal("20.000"))
                .lengthCm(new BigDecimal("60")).widthCm(new BigDecimal("40")).heightCm(new BigDecimal("33"))
                .billingType(BillingType.BY_VOLUME)
                .volumeCbm(new BigDecimal("0.0792"))
                .tariffPerKgUsd(new BigDecimal("180.0000"))
                .packingUsd(new BigDecimal("5.00"))
                .insuranceUsd(new BigDecimal("10.00"))
                .cargoCostUsd(new BigDecimal("29.06"))
                .cargoCostLocal(new BigDecimal("2905.60"))
                .netWeightKg(new BigDecimal("18.000"))
                .build();

        // Заглушки данных партии помечены lenient: тест про запрет выгрузки на FREE
        // нарочно обрывается до чтения данных, и Mockito счёл бы эти заглушки «лишними».
        lenient().when(accessGuard.requireBatch(anyLong(), anyLong())).thenReturn(batch);
        lenient().when(purchaseBatchRepository.getReferenceById(anyLong())).thenReturn(batch);
        lenient().when(cargoBoxRepository.findByBatchIdOrderByIdAsc(anyLong())).thenReturn(List.of(box));
        lenient().when(costCalculationService.summaryOf(anyLong())).thenReturn(new CostSummaryDto(
                2, 1, new BigDecimal("100.00"), new BigDecimal("10.00"), new BigDecimal("5.00"),
                new BigDecimal("2905.60"), new BigDecimal("3020.60"), new BigDecimal("18.000"),
                new BigDecimal("20.000"), new BigDecimal("0.060000"), new BigDecimal("0.0792")));
    }

    @Test
    @DisplayName("Экспорт на русский: лист «Коробки» с объёмом, плотностью и типом тарифа")
    void exportRussianHeaders() throws IOException {
        assertHeaders(service.exportBatch(7L, 1L, "ru"), "Коробки",
                "Тип тарифа", "Объём, м³", "Плотность, кг/м³");
    }

    @Test
    @DisplayName("Тариф FREE не получает выгрузку: запрет срабатывает до чтения данных партии")
    void exportIsBlockedForFreePlanBeforeAnyHeavyWork() {
        doThrow(new com.cargotracker.exception.PlanRestrictionException("только на тарифе PRO"))
                .when(planAccessPolicy).assertExportAllowed(7L);

        assertThatThrownBy(() -> service.exportBatch(7L, 1L, "ru"))
                .isInstanceOf(com.cargotracker.exception.PlanRestrictionException.class)
                .hasMessageContaining("только на тарифе PRO");

        // Тяжёлую работу (выборку позиций, коробок и вставку фото) не делаем зря.
        verify(batchItemRepository, never()).findAllByBatchId(anyLong());
        verify(accessGuard, never()).requireBatch(anyLong(), anyLong());
    }

    @Test
    @DisplayName("Экспорт на китайский: лист 货箱 и китайские подписи колонок")
    void exportChineseHeaders() throws IOException {
        assertHeaders(service.exportBatch(7L, 1L, "zh"), "货箱",
                "计费方式", "体积, 立方米", "密度, 公斤/立方米");
    }

    @Test
    @DisplayName("Экспорт на английский: лист Boxes и английские подписи")
    void exportEnglishHeaders() throws IOException {
        assertHeaders(service.exportBatch(7L, 1L, "en"), "Boxes",
                "Billing", "Volume, m³", "Density, kg/m³");
    }

    @Test
    @DisplayName("Неизвестный код языка и пустой lang дают русский")
    void unknownLanguageFallsBackToRussian() throws IOException {
        withNoItems();
        assertHeaders(service.exportBatch(7L, 1L, "de"), "Коробки", "Объём, м³");
        assertHeaders(service.exportBatch(7L, 1L), "Коробки", "Объём, м³");
    }

    @Test
    @DisplayName("Лист товаров: колонки «Фото», места и объём позиции")
    void itemsSheetHasPhotoAndVolumeColumns() throws IOException {
        when(batchItemRepository.findAllByBatchId(anyLong())).thenReturn(List.of(itemWithoutPhoto()));

        try (Workbook workbook = open(service.exportBatch(7L, 1L, "en"))) {
            Sheet items = workbook.getSheet("Items");
            Row header = items.getRow(0);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("Photo");
            assertThat(header.getCell(4).getStringCellValue()).isEqualTo("Packages (recv/exp)");
            assertThat(header.getCell(10).getStringCellValue()).isEqualTo("Unit volume, m³");
            assertThat(header.getCell(11).getStringCellValue()).isEqualTo("Item volume, m³");
            assertThat(header.getLastCellNum()).isEqualTo((short) 19);

            Row first = items.getRow(1);
            assertThat(first.getCell(4).getStringCellValue()).isEqualTo("2/5");
            // Фото нет — строка остаётся обычной высоты.
            assertThat(first.getHeight()).isLessThan((short) 500);
        }
    }

    @Test
    @DisplayName("Фото позиции вставляется миниатюрой в лист товаров")
    void photoIsEmbeddedIntoItemsSheet() throws IOException {
        String url = savePhotoIntoStorage();
        BatchItem item = itemWithoutPhoto();
        item.setPhotoUrls(new java.util.ArrayList<>(List.of(url, url)));
        when(batchItemRepository.findAllByBatchId(anyLong())).thenReturn(List.of(item));

        try (Workbook workbook = open(service.exportBatch(7L, 1L, "ru"))) {
            Sheet items = workbook.getSheet("Товары");
            // POI может один и тот же байтовый массив сохранить одной картинкой — поэтому 1 или 2.
            assertThat(workbook.getAllPictures()).as("миниатюры в книге").hasSizeBetween(1, 2);
            Row first = items.getRow(1);
            assertThat(first.getHeightInPoints()).isGreaterThanOrEqualTo(80f);
        }
    }

    @Test
    @DisplayName("Сводный лист: код клиента, предоплата и остаток к оплате")
    void summarySheetShowsClientAndPayments() throws IOException {
        withNoItems();
        try (Workbook workbook = open(service.exportBatch(7L, 1L, "ru"))) {
            Sheet summary = workbook.getSheet("Партия");
            StringBuilder keys = new StringBuilder();
            for (int i = 0; i <= summary.getLastRowNum(); i++) {
                Row row = summary.getRow(i);
                if (row != null && row.getCell(0) != null) {
                    keys.append(row.getCell(0).getStringCellValue()).append('|');
                }
            }
            assertThat(keys.toString())
                    .contains("Код клиента")
                    .contains("Предоплата, мест.")
                    .contains("Остаток к оплате, мест.")
                    .contains("Места (принято / ожидается)");

            Row clientRow = summary.getRow(1);
            assertThat(clientRow.getCell(1).getStringCellValue()).isEqualTo("K-104");
        }
    }

    @Test
    @DisplayName("Имя файла сохраняет иероглифы и убирает мусор из названия партии")
    void fileNameKeepsChineseCharacters() throws IOException {
        withNoItems();
        assertThat(service.exportBatch(7L, 1L, "zh").fileName()).isEqualTo("batch_Партия_中文_7.xlsx");
    }

    private void withNoItems() {
        when(batchItemRepository.findAllByBatchId(anyLong())).thenReturn(List.of());
    }

    private BatchItem itemWithoutPhoto() {
        return BatchItem.builder()
                .id(50L).batch(batch).box(box).name("Термос 500 мл").sku("TS-500")
                .unitPriceCny(new BigDecimal("35.0000")).quantity(4)
                .chinaShippingCny(new BigDecimal("12.0000"))
                .weightKgPerUnit(new BigDecimal("0.450"))
                .unitVolumeCbm(new BigDecimal("0.002000"))
                .goodsCostLocal(new BigDecimal("1680.00"))
                .chinaShippingCostLocal(new BigDecimal("144.00"))
                .buyerCommissionCostLocal(new BigDecimal("91.20"))
                .cargoCostPerUnitLocal(new BigDecimal("726.40"))
                .costPerUnitLocal(new BigDecimal("2640.40"))
                .totalCostLocal(new BigDecimal("10561.60"))
                .packagesExpected(5).packagesReceived(2)
                .photoUrls(new java.util.ArrayList<>())
                .build();
    }

    /** Пишем настоящий PNG через FileStorageService — проверка связки «диск -> Excel». */
    private String savePhotoIntoStorage() {
        try {
            BufferedImage image = new BufferedImage(1200, 900, BufferedImage.TYPE_INT_RGB);
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            ImageIO.write(image, "png", buffer);
            MockMultipartFile file = new MockMultipartFile("file", "vesy.png", "image/png", buffer.toByteArray());
            return fileStorageService.store(batch.getId(), 50L, file).url();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private void assertHeaders(ExcelFile file, String sheetName, String... expectedHeaders) throws IOException {
        try (Workbook workbook = open(file)) {
            Sheet sheet = workbook.getSheet(sheetName);
            assertThat(sheet).as("лист «%s» должен существовать", sheetName).isNotNull();
            Row header = sheet.getRow(0);
            StringBuilder joined = new StringBuilder();
            for (int i = 0; i < header.getLastCellNum(); i++) {
                joined.append(header.getCell(i).getStringCellValue()).append('|');
            }
            for (String expected : expectedHeaders) {
                assertThat(joined.toString()).contains(expected);
            }
        }
    }

    private Workbook open(ExcelFile file) {
        try {
            return new XSSFWorkbook(new ByteArrayInputStream(file.content()));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
