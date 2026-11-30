package com.cargotracker.service;

import com.cargotracker.dto.batch.CostSummaryDto;
import com.cargotracker.dto.export.ExcelFile;
import com.cargotracker.entity.BillingType;
import com.cargotracker.entity.CargoBox;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.repository.CargoBoxRepository;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.service.support.BatchAccessGuard;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/**
 * Экспорт в Excel проверяем как «чёрный ящик»: на входе язык, на выходе —
 * заголовки колонок. Так видно, что локализация и новые колонки (объём,
 * плотность, тип тарификации) действительно попадают в файл.
 */
@ExtendWith(MockitoExtension.class)
class ExcelExportServiceTest {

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

    private ExcelExportService service;
    private PurchaseBatch batch;
    private CargoBox box;

    @BeforeEach
    void setUp() {
        service = new ExcelExportService(purchaseBatchRepository, batchItemRepository,
                cargoBoxRepository, accessGuard, costCalculationService);

        batch = PurchaseBatch.builder()
                .id(1L).name("Партия 中文 №7").localCurrency("RUB")
                .rateCnyToLocal(new BigDecimal("12.000000"))
                .rateUsdToLocal(new BigDecimal("100.000000"))
                .commissionPercent(new BigDecimal("5.0000"))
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

        when(accessGuard.requireBatch(anyLong(), anyLong())).thenReturn(batch);
        when(purchaseBatchRepository.getReferenceById(anyLong())).thenReturn(batch);
        when(batchItemRepository.findAllByBatchId(anyLong())).thenReturn(List.of());
        when(cargoBoxRepository.findByBatchIdOrderByIdAsc(anyLong())).thenReturn(List.of(box));
        when(costCalculationService.summaryOf(anyLong())).thenReturn(new CostSummaryDto(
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
        assertHeaders(service.exportBatch(7L, 1L, "de"), "Коробки", "Тип тарифа", "Объём, м³");
        assertHeaders(service.exportBatch(7L, 1L), "Коробки", "Тип тарифа", "Объём, м³");
    }

    @Test
    @DisplayName("Лист товаров содержит колонки объёма 1 шт. и объёма позиции")
    void itemsSheetHasVolumeColumns() throws IOException {
        ExcelFile file = service.exportBatch(7L, 1L, "en");
        try (Workbook workbook = open(file)) {
            Sheet items = workbook.getSheet("Items");
            Row header = items.getRow(0);
            assertThat(header.getCell(8).getStringCellValue()).isEqualTo("Unit volume, m³");
            assertThat(header.getCell(9).getStringCellValue()).isEqualTo("Item volume, m³");
            assertThat(header.getLastCellNum()).isEqualTo((short) 17);
        }
    }

    @Test
    @DisplayName("Имя файла сохраняет иероглифы и убирает мусор из названия партии")
    void fileNameKeepsChineseCharacters() {
        assertThat(service.exportBatch(7L, 1L, "zh").fileName()).isEqualTo("batch_Партия_中文_7.xlsx");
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
