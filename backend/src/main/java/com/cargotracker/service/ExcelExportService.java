package com.cargotracker.service;

import com.cargotracker.dto.export.ExcelFile;
import com.cargotracker.entity.BatchItem;
import com.cargotracker.entity.CargoBox;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.repository.CargoBoxRepository;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.service.export.ExcelLabels;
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
 * Подписи листов, колонок и сводных строк переводятся на ru / en / zh
 * (query-параметр ?lang=). Денег «в руки» не отдаём — берём уже посчитанное
 * сервисом расчёта, чтобы Excel всегда совпадал с экраном.
 */
@Service
@RequiredArgsConstructor
public class ExcelExportService {

    private final PurchaseBatchRepository purchaseBatchRepository;
    private final BatchItemRepository batchItemRepository;
    private final CargoBoxRepository cargoBoxRepository;
    private final BatchAccessGuard accessGuard;
    private final CostCalculationService costCalculationService;

    /** Готовит xlsx для конкретной партии пользователя (язык подписей по умолчанию — ru). */
    @Transactional
    public ExcelFile exportBatch(Long userId, Long batchId) {
        return exportBatch(userId, batchId, ExcelLabels.RU);
    }

    /**
     * Готовит xlsx партии.
     *
     * @param lang подписи: zh (中文), ru (Русский), en (English); всё остальное -> ru
     */
    @Transactional
    public ExcelFile exportBatch(Long userId, Long batchId, String lang) {
        PurchaseBatch batch = accessGuard.requireBatch(batchId, userId);
        costCalculationService.recalculateBatch(batchId);
        PurchaseBatch fresh = purchaseBatchRepository.getReferenceById(batchId);

        List<BatchItem> items = batchItemRepository.findAllByBatchId(batchId);
        List<CargoBox> boxes = cargoBoxRepository.findByBatchIdOrderByIdAsc(batchId);
        ExcelLabels labels = ExcelLabels.of(lang);

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(workbook);
            writeSummarySheet(workbook, styles, labels, fresh);
            writeItemsSheet(workbook, styles, labels, items, fresh.getLocalCurrency());
            writeBoxesSheet(workbook, styles, labels, boxes, fresh.getLocalCurrency());
            workbook.write(out);
            return new ExcelFile(out.toByteArray(), buildFileName(batch));
        } catch (IOException ex) {
            throw new UncheckedIOException("Не удалось сформировать Excel-файл", ex);
        }
    }

    /** Имя файла: латиница, кириллица и иероглифы допустимы, прочие символы убираем. */
    private String buildFileName(PurchaseBatch batch) {
        String safeName = batch.getName()
                .replaceAll("[^\\p{IsHan}A-Za-z0-9\\u0400-\\u04FF _-]", "")
                .trim()
                .replace(' ', '_');
        return "batch_" + (safeName.isEmpty() ? batch.getId() : safeName) + ".xlsx";
    }

    private void writeSummarySheet(Workbook workbook, Styles styles, ExcelLabels labels, PurchaseBatch batch) {
        Sheet sheet = workbook.createSheet(labels.t("sheet.summary"));
        sheet.setColumnWidth(0, 34 * 256);
        sheet.setColumnWidth(1, 24 * 256);

        var totals = costCalculationService.summaryOf(batch.getId());
        int row = 0;
        row = kv(sheet, styles, row, labels.t("summary.batch"), batch.getName());
        row = kv(sheet, styles, row, labels.t("summary.status"), labels.t("status." + batch.getStatus()));
        row = kv(sheet, styles, row, labels.t("summary.currency"), batch.getLocalCurrency());
        row = number(sheet, styles, row, labels.t("summary.rateCny"), batch.getRateCnyToLocal());
        row = number(sheet, styles, row, labels.t("summary.rateUsd"), batch.getRateUsdToLocal());
        row = number(sheet, styles, row, labels.t("summary.commission"), batch.getCommissionPercent());
        row = number(sheet, styles, row, labels.t("summary.itemsCount"), BigDecimal.valueOf(totals.itemsCount()));
        row = number(sheet, styles, row, labels.t("summary.boxesCount"), BigDecimal.valueOf(totals.boxesCount()));
        row = number(sheet, styles, row, labels.t("summary.goodsCost"), totals.goodsCost());
        row = number(sheet, styles, row, labels.t("summary.chinaShipping"), totals.chinaShippingCost());
        row = number(sheet, styles, row, labels.t("summary.buyerCommission"), totals.buyerCommissionCost());
        row = number(sheet, styles, row, labels.t("summary.cargoCost"), totals.cargoCost());
        row = number(sheet, styles, row, labels.t("summary.totalCost"), totals.totalCost());
        row = number(sheet, styles, row, labels.t("summary.netWeight"), totals.netWeightKg(), styles.weight);
        row = number(sheet, styles, row, labels.t("summary.grossWeight"), grossWeightOf(boxesOf(batch.getId())), styles.weight);
        row = number(sheet, styles, row, labels.t("summary.netVolume"), totals.netVolumeCbm(), styles.volume);
        number(sheet, styles, row, labels.t("summary.boxVolume"), totals.boxVolumeCbm(), styles.volume);
    }

    private List<CargoBox> boxesOf(Long batchId) {
        return cargoBoxRepository.findByBatchIdOrderByIdAsc(batchId);
    }

    private BigDecimal grossWeightOf(List<CargoBox> boxes) {
        return boxes.stream().map(CargoBox::getGrossWeightKg)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void writeItemsSheet(Workbook workbook, Styles styles, ExcelLabels labels,
                                 List<BatchItem> items, String currency) {
        Sheet sheet = workbook.createSheet(labels.t("sheet.items"));
        String[] headers = labels.itemHeaders();
        writeHeader(sheet, styles, headers);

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
            numberCell(row, col++, styles.volume, item.getUnitVolumeCbm());
            numberCell(row, col++, styles.volume, calculatorNetVolume(item));
            text(row, col++, styles.plain, item.getChinaTrackingNo());
            numberCell(row, col++, styles.money, item.getGoodsCostLocal());
            numberCell(row, col++, styles.money, item.getChinaShippingCostLocal());
            numberCell(row, col++, styles.money, item.getBuyerCommissionCostLocal());
            numberCell(row, col++, styles.money, item.getCargoCostPerUnitLocal().multiply(BigDecimal.valueOf(item.getQuantity())));
            numberCell(row, col++, styles.highlight, item.getCostPerUnitLocal());
            numberCell(row, col, styles.highlight, item.getTotalCostLocal());
        }
        for (int i = 0; i < headers.length; i++) {
            sheet.autoSizeColumn(i);
        }
        BigDecimal totalItems = items.stream().map(BatchItem::getTotalCostLocal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Row total = sheet.createRow(rowIndex + 1);
        text(total, 0, styles.bold, labels.t("row.total") + ", " + currency);
        numberCell(total, headers.length - 1, styles.highlight, totalItems);
    }

    /** Объём позиции для отчёта: объём 1 шт. * количество. */
    private BigDecimal calculatorNetVolume(BatchItem item) {
        BigDecimal unit = item.getUnitVolumeCbm() == null ? BigDecimal.ZERO : item.getUnitVolumeCbm();
        return unit.multiply(BigDecimal.valueOf(item.getQuantity())).setScale(6, java.math.RoundingMode.HALF_UP);
    }

    private void writeBoxesSheet(Workbook workbook, Styles styles, ExcelLabels labels,
                                 List<CargoBox> boxes, String currency) {
        Sheet sheet = workbook.createSheet(labels.t("sheet.boxes"));
        String[] headers = labels.boxHeaders();
        writeHeader(sheet, styles, headers);

        int rowIndex = 1;
        for (CargoBox box : boxes) {
            Row row = sheet.createRow(rowIndex++);
            int col = 0;
            text(row, col++, styles.plain, box.getBoxNumber());
            text(row, col++, styles.plain, labels.t("billing." + box.billingTypeOrDefault()));
            numberCell(row, col++, styles.weight, box.getGrossWeightKg());
            numberCell(row, col++, styles.weight, box.getNetWeightKg());
            text(row, col++, styles.plain, dimensionsText(box));
            numberCell(row, col++, styles.volume, box.getVolumeCbm());
            numberCell(row, col++, styles.density, box.getDensityKgPerCbm());
            numberCell(row, col++, styles.money, box.getTariffPerKgUsd());
            numberCell(row, col++, styles.money, box.getPackingUsd());
            numberCell(row, col++, styles.money, box.getInsuranceUsd());
            numberCell(row, col++, styles.money, box.getCargoCostUsd());
            numberCell(row, col, styles.highlight, box.getCargoCostLocal());
        }
        for (int i = 0; i < headers.length; i++) {
            sheet.autoSizeColumn(i);
        }
        BigDecimal totalUsd = boxes.stream().map(CargoBox::getCargoCostUsd).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalLocal = boxes.stream().map(CargoBox::getCargoCostLocal).reduce(BigDecimal.ZERO, BigDecimal::add);
        Row total = sheet.createRow(rowIndex + 1);
        text(total, 0, styles.bold, labels.t("row.total") + ", " + currency);
        numberCell(total, 10, styles.money, totalUsd);
        numberCell(total, 11, styles.highlight, totalLocal);
    }

    /** Габариты в одну строку: «60×50×40 см» либо «—», если коробку не измерили. */
    private String dimensionsText(CargoBox box) {
        if (!box.hasAllDimensions()) {
            return "—";
        }
        return box.getLengthCm().stripTrailingZeros().toPlainString() + "×"
                + box.getWidthCm().stripTrailingZeros().toPlainString() + "×"
                + box.getHeightCm().stripTrailingZeros().toPlainString() + " см";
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
        return number(sheet, styles, rowIndex, key, value, styles.money);
    }

    private int number(Sheet sheet, Styles styles, int rowIndex, String key, BigDecimal value, CellStyle valueStyle) {
        Row row = sheet.createRow(rowIndex);
        text(row, 0, styles.bold, key);
        numberCell(row, 1, valueStyle, value);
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
        private final CellStyle volume;
        private final CellStyle density;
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

            volume = workbook.createCellStyle();
            volume.setDataFormat(workbook.createDataFormat().getFormat("#,##0.000000"));

            density = workbook.createCellStyle();
            density.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));

            highlight = workbook.createCellStyle();
            highlight.setFont(boldFont);
            highlight.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));
        }
    }
}
