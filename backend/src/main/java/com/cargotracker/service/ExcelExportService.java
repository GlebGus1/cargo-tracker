package com.cargotracker.service;

import com.cargotracker.dto.export.ExcelFile;
import com.cargotracker.entity.BatchItem;
import com.cargotracker.entity.CargoBox;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.repository.CargoBoxRepository;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.service.export.ExcelLabels;
import com.cargotracker.service.export.ExcelPhotoWriter;
import com.cargotracker.service.export.ExcelStyles;
import com.cargotracker.service.storage.FileStorageService;
import com.cargotracker.service.support.BatchAccessGuard;
import com.cargotracker.service.support.PlanAccessPolicy;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Экспорт партии в .xlsx (Apache POI). Три листа: сводка, товары, коробки.
 *
 * Подписи листов, колонок и сводных строк переводятся на ru / en / zh
 * (query-параметр ?lang=). Денег «в руки» не отдаём — берём уже посчитанное
 * сервисом расчёта, чтобы Excel всегда совпадал с экраном.
 *
 * Лист товаров начинается с колонки «Фото / 照片»: миниатюры (до двух на строку)
 * вставляет {@link ExcelPhotoWriter}, там же учёт мест «принято/ожидается».
 * В сводке печатаются код клиента, предоплата и остаток к оплате.
 *
 * Выгрузка доступна только тарифу PRO (и ADMIN): на FREE {@link PlanAccessPolicy}
 * отдаёт 403 с кодом PRO_REQUIRED — так у пользователя есть мотивация
 * попросить PRO у администратора.
 */
@Service
@RequiredArgsConstructor
public class ExcelExportService {

    /** Колонка с фото — первая, её ширину задаёт ExcelPhotoWriter, autoSize для неё не нужен. */
    private static final int PHOTO_COLUMN = 0;

    private final PurchaseBatchRepository purchaseBatchRepository;
    private final BatchItemRepository batchItemRepository;
    private final CargoBoxRepository cargoBoxRepository;
    private final BatchAccessGuard accessGuard;
    private final CostCalculationService costCalculationService;
    private final FileStorageService fileStorageService;
    private final PlanAccessPolicy planAccessPolicy;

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
        // Тариф FREE не умеет выгрузку (в том числе с фотографиями) — это «платная»
        // функция. Ошибку бросаем до работы с POI: Пользователь сразу получает
        // 403 PRO_REQUIRED, без пустой траты секунд на формирование документа.
        planAccessPolicy.assertExportAllowed(userId);
        PurchaseBatch batch = accessGuard.requireBatch(batchId, userId);
        costCalculationService.recalculateBatch(batchId);
        PurchaseBatch fresh = purchaseBatchRepository.getReferenceById(batchId);

        List<BatchItem> items = batchItemRepository.findAllByBatchId(batchId);
        List<CargoBox> boxes = cargoBoxRepository.findByBatchIdOrderByIdAsc(batchId);
        ExcelLabels labels = ExcelLabels.of(lang);

        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ExcelStyles styles = new ExcelStyles(workbook);
            writeSummarySheet(workbook, styles, labels, fresh, items, boxes);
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

    private void writeSummarySheet(XSSFWorkbook workbook, ExcelStyles styles, ExcelLabels labels,
                                   PurchaseBatch batch, List<BatchItem> items, List<CargoBox> boxes) {
        Sheet sheet = workbook.createSheet(labels.t("sheet.summary"));
        sheet.setColumnWidth(0, 34 * 256);
        sheet.setColumnWidth(1, 24 * 256);

        var totals = costCalculationService.summaryOf(batch.getId());
        BigDecimal grossWeight = boxes.stream().map(CargoBox::getGrossWeightKg)
                .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal prepayment = batch.getPrepaymentLocal() == null ? BigDecimal.ZERO : batch.getPrepaymentLocal();
        BigDecimal balance = totals.totalCost().subtract(prepayment).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        int row = 0;
        row = kv(sheet, styles, row, labels.t("summary.batch"), batch.getName());
        row = kv(sheet, styles, row, labels.t("summary.clientCode"),
                batch.getClientCode() == null || batch.getClientCode().isBlank() ? "—" : batch.getClientCode());
        row = kv(sheet, styles, row, labels.t("summary.status"), labels.t("status." + batch.getStatus()));
        row = kv(sheet, styles, row, labels.t("summary.currency"), batch.getLocalCurrency());
        row = number(sheet, styles, row, labels.t("summary.rateCny"), batch.getRateCnyToLocal());
        row = number(sheet, styles, row, labels.t("summary.rateUsd"), batch.getRateUsdToLocal());
        row = number(sheet, styles, row, labels.t("summary.commission"), batch.getCommissionPercent());
        row = number(sheet, styles, row, labels.t("summary.itemsCount"), BigDecimal.valueOf(totals.itemsCount()));
        row = number(sheet, styles, row, labels.t("summary.boxesCount"), BigDecimal.valueOf(totals.boxesCount()));
        row = kv(sheet, styles, row, labels.t("summary.packages"), packagesText(sumExpected(items), sumReceived(items)));
        row = number(sheet, styles, row, labels.t("summary.goodsCost"), totals.goodsCost());
        row = number(sheet, styles, row, labels.t("summary.chinaShipping"), totals.chinaShippingCost());
        row = number(sheet, styles, row, labels.t("summary.buyerCommission"), totals.buyerCommissionCost());
        row = number(sheet, styles, row, labels.t("summary.cargoCost"), totals.cargoCost());
        row = number(sheet, styles, row, labels.t("summary.totalCost"), totals.totalCost());
        row = number(sheet, styles, row, labels.t("summary.prepayment"), prepayment);
        row = number(sheet, styles, row, labels.t("summary.balanceDue"), balance, styles.highlight());
        row = number(sheet, styles, row, labels.t("summary.netWeight"), totals.netWeightKg(), styles.weight());
        row = number(sheet, styles, row, labels.t("summary.grossWeight"), grossWeight, styles.weight());
        row = number(sheet, styles, row, labels.t("summary.netVolume"), totals.netVolumeCbm(), styles.volume());
        number(sheet, styles, row, labels.t("summary.boxVolume"), totals.boxVolumeCbm(), styles.volume());
    }

    private void writeItemsSheet(XSSFWorkbook workbook, ExcelStyles styles, ExcelLabels labels,
                                 List<BatchItem> items, String currency) {
        XSSFSheet sheet = workbook.createSheet(labels.t("sheet.items"));
        String[] headers = labels.itemHeaders();
        writeHeader(sheet, styles, headers);
        ExcelPhotoWriter photoWriter = new ExcelPhotoWriter(workbook, sheet, PHOTO_COLUMN);

        int rowIndex = 1;
        for (BatchItem item : items) {
            Row row = sheet.createRow(rowIndex++);
            int col = 0;
            // Колонка 0 заполняется картинкой, пустую ячейку всё равно создаём —
            // иначе стили и граница столбца «поедут».
            text(row, col++, styles.plain(), "");
            text(row, col++, styles.plain(), item.getName());
            text(row, col++, styles.plain(), item.getSku());
            text(row, col++, styles.plain(), item.getBox() == null ? "—" : item.getBox().getBoxNumber());
            text(row, col++, styles.text(), packagesText(item));
            numberCell(row, col++, styles.number(), BigDecimal.valueOf(item.getQuantity()));
            numberCell(row, col++, styles.money(), item.getUnitPriceCny());
            numberCell(row, col++, styles.money(), item.getUnitPriceCny().multiply(BigDecimal.valueOf(item.getQuantity())));
            numberCell(row, col++, styles.money(), item.getChinaShippingCny());
            numberCell(row, col++, styles.weight(), item.getWeightKgPerUnit());
            numberCell(row, col++, styles.volume(), item.getUnitVolumeCbm());
            numberCell(row, col++, styles.volume(), itemNetVolume(item));
            text(row, col++, styles.plain(), item.getChinaTrackingNo());
            numberCell(row, col++, styles.money(), item.getGoodsCostLocal());
            numberCell(row, col++, styles.money(), item.getChinaShippingCostLocal());
            numberCell(row, col++, styles.money(), item.getBuyerCommissionCostLocal());
            numberCell(row, col++, styles.money(), item.getCargoCostPerUnitLocal().multiply(BigDecimal.valueOf(item.getQuantity())));
            numberCell(row, col++, styles.highlight(), item.getCostPerUnitLocal());
            numberCell(row, col, styles.highlight(), item.getTotalCostLocal());

            photoWriter.writePhotos(row, photosOf(item));
        }
        // Колонку с фото не автоподгоняем: её ширина заранее подогнана под миниатюры.
        for (int i = PHOTO_COLUMN + 1; i < headers.length; i++) {
            sheet.autoSizeColumn(i);
        }
        BigDecimal totalItems = items.stream().map(BatchItem::getTotalCostLocal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Row total = sheet.createRow(rowIndex + 1);
        text(total, PHOTO_COLUMN + 1, styles.bold(), labels.t("row.total") + ", " + currency);
        numberCell(total, headers.length - 1, styles.highlight(), totalItems);
    }

    /** Байты фотографий позиции: берём с диска только существующие файлы, максимум два. */
    private List<byte[]> photosOf(BatchItem item) {
        List<String> urls = item.getPhotoUrls();
        if (urls == null || urls.isEmpty()) {
            return List.of();
        }
        List<byte[]> photos = new ArrayList<>(ExcelPhotoWriter.MAX_PHOTOS_PER_ROW);
        for (String url : urls) {
            if (photos.size() >= ExcelPhotoWriter.MAX_PHOTOS_PER_ROW) {
                break;
            }
            if (fileStorageService.exists(url)) {
                photos.add(fileStorageService.readBytes(url));
            }
        }
        return photos;
    }

    private String packagesText(BatchItem item) {
        return packagesText(intOrZero(item.getPackagesReceived()), intOrZero(item.getPackagesExpected()));
    }

    private String packagesText(int received, int expected) {
        return received + "/" + expected;
    }

    private int sumExpected(List<BatchItem> items) {
        return items.stream().mapToInt(item -> intOrZero(item.getPackagesExpected())).sum();
    }

    private int sumReceived(List<BatchItem> items) {
        return items.stream().mapToInt(item -> intOrZero(item.getPackagesReceived())).sum();
    }

    private int intOrZero(Integer value) {
        return value == null ? 0 : value;
    }

    /** Объём позиции для отчёта: объём 1 шт. * количество. */
    private BigDecimal itemNetVolume(BatchItem item) {
        BigDecimal unit = item.getUnitVolumeCbm() == null ? BigDecimal.ZERO : item.getUnitVolumeCbm();
        return unit.multiply(BigDecimal.valueOf(item.getQuantity())).setScale(6, RoundingMode.HALF_UP);
    }

    private void writeBoxesSheet(XSSFWorkbook workbook, ExcelStyles styles, ExcelLabels labels,
                                 List<CargoBox> boxes, String currency) {
        Sheet sheet = workbook.createSheet(labels.t("sheet.boxes"));
        String[] headers = labels.boxHeaders();
        writeHeader(sheet, styles, headers);

        int rowIndex = 1;
        for (CargoBox box : boxes) {
            Row row = sheet.createRow(rowIndex++);
            int col = 0;
            text(row, col++, styles.plain(), box.getBoxNumber());
            text(row, col++, styles.plain(), labels.t("billing." + box.billingTypeOrDefault()));
            numberCell(row, col++, styles.weight(), box.getGrossWeightKg());
            numberCell(row, col++, styles.weight(), box.getNetWeightKg());
            text(row, col++, styles.plain(), dimensionsText(box));
            numberCell(row, col++, styles.volume(), box.getVolumeCbm());
            numberCell(row, col++, styles.density(), box.getDensityKgPerCbm());
            numberCell(row, col++, styles.money(), box.getTariffPerKgUsd());
            numberCell(row, col++, styles.money(), box.getPackingUsd());
            numberCell(row, col++, styles.money(), box.getInsuranceUsd());
            numberCell(row, col++, styles.money(), box.getCargoCostUsd());
            numberCell(row, col, styles.highlight(), box.getCargoCostLocal());
        }
        for (int i = 0; i < headers.length; i++) {
            sheet.autoSizeColumn(i);
        }
        BigDecimal totalUsd = boxes.stream().map(CargoBox::getCargoCostUsd).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalLocal = boxes.stream().map(CargoBox::getCargoCostLocal).reduce(BigDecimal.ZERO, BigDecimal::add);
        Row total = sheet.createRow(rowIndex + 1);
        text(total, 0, styles.bold(), labels.t("row.total") + ", " + currency);
        numberCell(total, 10, styles.money(), totalUsd);
        numberCell(total, 11, styles.highlight(), totalLocal);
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

    private void writeHeader(Sheet sheet, ExcelStyles styles, String[] headers) {
        Row header = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(styles.header());
        }
        sheet.createFreezePane(0, 1);
    }

    private int kv(Sheet sheet, ExcelStyles styles, int rowIndex, String key, String value) {
        Row row = sheet.createRow(rowIndex);
        text(row, 0, styles.bold(), key);
        text(row, 1, styles.plain(), value);
        return rowIndex + 1;
    }

    private int number(Sheet sheet, ExcelStyles styles, int rowIndex, String key, BigDecimal value) {
        return number(sheet, styles, rowIndex, key, value, styles.money());
    }

    private int number(Sheet sheet, ExcelStyles styles, int rowIndex, String key, BigDecimal value, CellStyle valueStyle) {
        Row row = sheet.createRow(rowIndex);
        text(row, 0, styles.bold(), key);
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
}
