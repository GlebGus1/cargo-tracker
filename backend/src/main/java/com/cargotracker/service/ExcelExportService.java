package com.cargotracker.service;

import com.cargotracker.dto.export.ExcelFile;
import com.cargotracker.entity.BatchItem;
import com.cargotracker.entity.CargoBox;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.exception.NotFoundException;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.repository.CargoBoxRepository;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.service.support.BatchAccessGuard;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.List;

/**
 * Экспорт партии в .xlsx (Apache POI). Три листа: сводка, товары, коробки.
 * Денег «в руки» не отдаём — считаем только то, что уже посчитано сервисом расчёта.
 */
@Service
@RequiredArgsConstructor
public class ExcelExportService {

    private static final String[] ITEM_HEADERS = {
            "Товар", "Артикул", "Коробка", "Кол-во", "Цена, CNY", "Сумма, CNY",
            "Доставка КНР, CNY", "Вес 1 шт, кг", "Трек КНР",
            "Товар, мест.", "Доставка КНР, мест.", "Комиссия, мест.", "Карго, мест.",
            "Себестоимость 1 шт, мест.", "Итого позиции, мест."
    };

    private static final String[] BOX_HEADERS = {
            "Коробка", "Вес брутто, кг", "Чистый вес, кг", "Тариф, $/кг",
            "Упаковка, $", "Страховка, $", "Доставка, $", "Доставка, мест."
    };

    private final PurchaseBatchRepository purchaseBatchRepository;
    private final BatchItemRepository batchItemRepository;
    private final CargoBoxRepository cargoBoxRepository;
    private final BatchAccessGuard accessGuard;
    private final CostCalculationService costCalculationService;

    /** Готовит xlsx для конкретной партии пользователя. */
    @Transactional
    public ExcelFile exportBatch(Long userId, Long batchId) {
        PurchaseBatch batch = accessGuard.requireBatch(batchId, userId);
        costCalculationService.recalculateBatch(batchId);
        PurchaseBatch fresh = purchaseBatchRepository.getReferenceById(batchId);

        List<BatchItem> items = batchItemRepository.findAllByBatchId(batchId);
        List<CargoBox> boxes = cargoBoxRepository.findByBatchIdOrderByIdAsc(batchId);

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(workbook);
            writeSummarySheet(workbook, styles, fresh);
            writeItemsSheet(workbook, styles, items, fresh.getLocalCurrency());
            writeBoxesSheet(workbook, styles, boxes, fresh.getLocalCurrency());
            workbook.write(out);
            return new ExcelFile(out.toByteArray(), buildFileName(batch));
        } catch (IOException ex) {
            throw new UncheckedIOException("Не удалось сформировать Excel-файл", ex);
        }
    }

    private String buildFileName(PurchaseBatch batch) {
        String safeName = batch.getName().replaceAll("[^A-Za-z0-9\\u0400-\\u04FF _-]", "").trim().replace(' ', '_');
        return "batch_" + (safeName.isEmpty() ? batch.getId() : safeName) + ".xlsx";
    }

    private void writeSummarySheet(Workbook workbook, Styles styles, PurchaseBatch batch) {
        Sheet sheet = workbook.createSheet("Партия");
        sheet.setColumnWidth(0, 34 * 256);
        sheet.setColumnWidth(1, 24 * 256);

        var totals = costCalculationService.summaryOf(batch.getId());
        int row = 0;
        row = kv(sheet, styles, row, "Партия", batch.getName());
        row = kv(sheet, styles, row, "Статус", batch.getStatus().name());
        row = kv(sheet, styles, row, "Локальная валюта", batch.getLocalCurrency());
        row = number(sheet, styles, row, "Курс CNY -> мест.", batch.getRateCnyToLocal());
        row = number(sheet, styles, row, "Курс USD -> мест.", batch.getRateUsdToLocal());
        row = number(sheet, styles, row, "Комиссия байера, %", batch.getCommissionPercent());
        row = number(sheet, styles, row, "Позиций товаров", BigDecimal.valueOf(totals.itemsCount()));
        row = number(sheet, styles, row, "Карго-коробок", BigDecimal.valueOf(totals.boxesCount()));
        row = number(sheet, styles, row, "Стоимость товара, мест.", totals.goodsCost());
        row = number(sheet, styles, row, "Доставка по Китаю, мест.", totals.chinaShippingCost());
        row = number(sheet, styles, row, "Комиссия байера, мест.", totals.buyerCommissionCost());
        row = number(sheet, styles, row, "Карго-доставка, мест.", totals.cargoCost());
        row = number(sheet, styles, row, "ПОЛНАЯ СЕБЕСТОИМОСТЬ, мест.", totals.totalCost());
        row = number(sheet, styles, row, "Чистый вес, кг", totals.netWeightKg());
        kv(sheet, styles, row, "Вес брутто (коробки), кг",
                boxesSummary(batch.getId()).toPlainString());
    }

    private BigDecimal boxesSummary(Long batchId) {
        return cargoBoxRepository.findByBatchIdOrderByIdAsc(batchId).stream()
                .map(CargoBox::getGrossWeightKg)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void writeItemsSheet(Workbook workbook, Styles styles, List<BatchItem> items, String currency) {
        Sheet sheet = workbook.createSheet("Товары");
        writeHeader(sheet, styles, ITEM_HEADERS);
        int rowIndex = 1;
        for (BatchItem item : items) {
            Row row = sheet.createRow(rowIndex++);
            int col = 0;
            text(row, col++, styles.plain, item.getName());
            text(row, col++, styles.plain, item.getSku());
            text(row, col++, styles.plain, item.getBox() == null ? "—" : item.getBox().getBoxNumber());
            numberCell(row, col++, styles.number, BigDecimal.valueOf(item.getQuantity()));
            numberCell(row, col++, styles.money, item.getUnitPriceCny());
            numberCell(row, col++, styles.money, item.getUnitPriceCny().multiply(BigDecimal.valueOf(item.getQuantity())));
            numberCell(row, col++, styles.money, item.getChinaShippingCny());
            numberCell(row, col++, styles.weight, item.getWeightKgPerUnit());
            text(row, col++, styles.plain, item.getChinaTrackingNo());
            numberCell(row, col++, styles.money, item.getGoodsCostLocal());
            numberCell(row, col++, styles.money, item.getChinaShippingCostLocal());
            numberCell(row, col++, styles.money, item.getBuyerCommissionCostLocal());
            numberCell(row, col++, styles.money, item.getCargoCostPerUnitLocal().multiply(BigDecimal.valueOf(item.getQuantity())));
            numberCell(row, col++, styles.highlight, item.getCostPerUnitLocal());
            numberCell(row, col, styles.highlight, item.getTotalCostLocal());
        }
        for (int i = 0; i < ITEM_HEADERS.length; i++) {
            sheet.autoSizeColumn(i);
        }
        BigDecimal totalItems = items.stream().map(BatchItem::getTotalCostLocal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Row total = sheet.createRow(rowIndex + 1);
        text(total, 0, styles.bold, "Итого, " + currency);
        numberCell(total, ITEM_HEADERS.length - 1, styles.highlight, totalItems);
    }

    private void writeBoxesSheet(Workbook workbook, Styles styles, List<CargoBox> boxes, String currency) {
        Sheet sheet = workbook.createSheet("Коробки");
        writeHeader(sheet, styles, BOX_HEADERS);
        int rowIndex = 1;
        for (CargoBox box : boxes) {
            Row row = sheet.createRow(rowIndex++);
            int col = 0;
            text(row, col++, styles.plain, box.getBoxNumber());
            numberCell(row, col++, styles.weight, box.getGrossWeightKg());
            numberCell(row, col++, styles.weight, box.getNetWeightKg());
            numberCell(row, col++, styles.money, box.getTariffPerKgUsd());
            numberCell(row, col++, styles.money, box.getPackingUsd());
            numberCell(row, col++, styles.money, box.getInsuranceUsd());
            numberCell(row, col++, styles.money, box.getCargoCostUsd());
            numberCell(row, col, styles.highlight, box.getCargoCostLocal());
        }
        for (int i = 0; i < BOX_HEADERS.length; i++) {
            sheet.autoSizeColumn(i);
        }
        BigDecimal totalUsd = boxes.stream().map(CargoBox::getCargoCostUsd).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalLocal = boxes.stream().map(CargoBox::getCargoCostLocal).reduce(BigDecimal.ZERO, BigDecimal::add);
        Row total = sheet.createRow(rowIndex + 1);
        text(total, 0, styles.bold, "Итого, " + currency);
        numberCell(total, 6, styles.money, totalUsd);
        numberCell(total, 7, styles.highlight, totalLocal);
    }

    private void writeHeader(Sheet sheet, Styles styles, String[] headers) {
        Row header = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(styles.header);
        }
        sheet.createFreezePane(0, 1);
    }

    private int kv(Sheet sheet, Styles styles, int rowIndex, String key, String value) {
        Row row = sheet.createRow(rowIndex);
        text(row, 0, styles.bold, key);
        text(row, 1, styles.plain, value);
        return rowIndex + 1;
    }

    private int number(Sheet sheet, Styles styles, int rowIndex, String key, BigDecimal value) {
        Row row = sheet.createRow(rowIndex);
        text(row, 0, styles.bold, key);
        numberCell(row, 1, styles.money, value);
        return rowIndex + 1;
    }

    private void text(Row row, int column, CellStyle style, String value) {
        Cell cell = row.createCell(column);
        cell.setCellStyle(style);
        cell.setCellValue(value == null ? "" : value);
    }

    private void numberCell(Row row, int column, CellStyle style, BigDecimal value) {
        Cell cell = row.createCell(column);
        cell.setCellStyle(style);
        cell.setCellValue(value == null ? 0d : value.doubleValue());
    }

    /** Набор стилей создаём один раз на книгу: у POI жёсткий лимит на число стилей. */
    private static final class Styles {
        private final CellStyle plain;
        private final CellStyle bold;
        private final CellStyle header;
        private final CellStyle money;
        private final CellStyle number;
        private final CellStyle weight;
        private final CellStyle highlight;

        private Styles(Workbook workbook) {
            Font boldFont = workbook.createFont();
            boldFont.setBold(true);

            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());

            plain = workbook.createCellStyle();

            bold = workbook.createCellStyle();
            bold.setFont(boldFont);

            header = workbook.createCellStyle();
            header.setFont(headerFont);
            header.setAlignment(HorizontalAlignment.CENTER);
            header.setWrapText(true);
            header.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            money = workbook.createCellStyle();
            money.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));

            number = workbook.createCellStyle();
            number.setDataFormat(workbook.createDataFormat().getFormat("#,##0"));

            weight = workbook.createCellStyle();
            weight.setDataFormat(workbook.createDataFormat().getFormat("#,##0.000"));

            highlight = workbook.createCellStyle();
            highlight.setFont(boldFont);
            highlight.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));
        }
    }
}
