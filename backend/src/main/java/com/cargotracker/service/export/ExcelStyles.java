package com.cargotracker.service.export;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Workbook;

/**
 * Набор стилей книги Excel.
 *
 * Создаём ровно один раз на Workbook: у XSSF жёсткий лимит на количество
 * стилей (32k), поэтому стили нельзя создавать внутри цикла по строкам.
 */
public final class ExcelStyles {

    private final CellStyle plain;
    private final CellStyle bold;
    private final CellStyle header;
    private final CellStyle money;
    private final CellStyle number;
    private final CellStyle weight;
    private final CellStyle volume;
    private final CellStyle density;
    private final CellStyle highlight;
    private final CellStyle text;

    public ExcelStyles(Workbook workbook) {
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

        // Для «2/5» и текстовых полей клиента: по центру, без форматирования чисел.
        text = workbook.createCellStyle();
        text.setAlignment(HorizontalAlignment.CENTER);
    }

    public CellStyle plain() {
        return plain;
    }

    public CellStyle bold() {
        return bold;
    }

    public CellStyle header() {
        return header;
    }

    public CellStyle money() {
        return money;
    }

    public CellStyle number() {
        return number;
    }

    public CellStyle weight() {
        return weight;
    }

    public CellStyle volume() {
        return volume;
    }

    public CellStyle density() {
        return density;
    }

    public CellStyle highlight() {
        return highlight;
    }

    public CellStyle text() {
        return text;
    }
}
