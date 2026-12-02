package com.cargotracker.service.export;

import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.List;

/**
 * Вставка миниатю фотографий прямо в ячейку листа Excel (XSSFDrawing + XSSFClientAnchor).
 *
 * Как это работает:
 * 1) колонка с фото заранее расширяется ({@link #COLUMN_CHARS}), а строка с фото
 *    становится высокой ({@link #ROW_HEIGHT_POINTS}) — картинка не наезжает на соседей;
 * 2) размеры картинки берём из самого файла (ImageIO читает только заголовок, не декодируя
 *    весь кадр), вписываем в «слот» ячейки с сохранением пропорций;
 * 3) координаты задаём в EMU (1 px = 9525 EMU): start — левый верхний угол ячейки,
 *    конец — та же ячейка со смещением. Картинка привязана к ячейке и переезжает вместе с ней.
 *
 * В строку вставляем максимум две фотографии: фото товара и фото накладной/на весах.
 */
@Slf4j
public final class ExcelPhotoWriter {

    /** Ширина колонки с фото в символах (~190 px): хватает на две миниатюры. */
    public static final int COLUMN_CHARS = 26;
    /** Высота строки с фото в пунктах (~107 px). */
    public static final int ROW_HEIGHT_POINTS = 80;
    /** Больше двух картинок в строку не кладём — лист перестаёт читаться. */
    public static final int MAX_PHOTOS_PER_ROW = 2;

    private static final int EMU_PER_PIXEL = 9525;
    private static final int PADDING_PX = 3;

    private final XSSFWorkbook workbook;
    private final XSSFSheet sheet;
    private final XSSFDrawing drawing;
    private final int column;

    public ExcelPhotoWriter(XSSFWorkbook workbook, XSSFSheet sheet, int photoColumn) {
        this.workbook = workbook;
        this.sheet = sheet;
        this.column = photoColumn;
        this.drawing = sheet.createDrawingPatriarch();
        this.sheet.setColumnWidth(photoColumn, COLUMN_CHARS * 256);
    }

    /**
     * Вставляет фотографии в строку. Возвращает количество вставленных картинок —
     * вызывающему коду это нужно, чтобы осознанно оставить высоту строки маленькой,
     * если фото нет.
     */
    public int writePhotos(Row row, List<byte[]> photos) {
        if (row == null || photos == null || photos.isEmpty()) {
            return 0;
        }
        List<byte[]> selected = photos.size() > MAX_PHOTOS_PER_ROW
                ? photos.subList(0, MAX_PHOTOS_PER_ROW) : photos;

        row.setHeightInPoints(ROW_HEIGHT_POINTS);
        int slotWidth = (columnPixels() - PADDING_PX * (selected.size() + 1)) / selected.size();
        int slotHeight = rowPixels() - 2 * PADDING_PX;

        int inserted = 0;
        for (byte[] photo : selected) {
            int pictureIndex = addPicture(photo);
            if (pictureIndex < 0) {
                continue;
            }
            int[] size = fit(pixelSize(photo), slotWidth, slotHeight);
            int dx1 = PADDING_PX + inserted * (slotWidth + PADDING_PX);
            XSSFClientAnchor anchor = new XSSFClientAnchor(
                    emu(dx1), emu(PADDING_PX), column, row.getRowNum(),
                    emu(dx1 + size[0]), emu(PADDING_PX + size[1]), column, row.getRowNum());
            drawing.createPicture(anchor, pictureIndex);
            inserted++;
        }
        return inserted;
    }

    /**
     * Тип картинки по «магическим» байтам: POI сам не определяет формат содержимого.
     * Наш storage и так переписывает всё в JPEG/PNG, так что других форматов здесь быть не должно.
     */
    private int pictureType(byte[] photo) {
        boolean jpeg = photo.length > 2 && (photo[0] & 0xFF) == 0xFF && (photo[1] & 0xFF) == 0xD8;
        return jpeg ? Workbook.PICTURE_TYPE_JPEG : Workbook.PICTURE_TYPE_PNG;
    }

    private int addPicture(byte[] photo) {
        try {
            // В POI 5.x addPicture не бросает checked-исключения, но может ругнуться на битые данные.
            return workbook.addPicture(photo, pictureType(photo));
        } catch (RuntimeException ex) {
            log.warn("Не удалось вставить фото в Excel: {}", ex.getMessage());
            return -1;
        }
    }

    /** Ширина и высота картинки в px без полного декодирования файла. */
    private int[] pixelSize(byte[] photo) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(photo))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                return new int[]{reader.getWidth(0), reader.getHeight(0)};
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException ex) {
            log.debug("Размеры фото не прочитать ({}), вставим в размер слота", ex.getMessage());
            return null;
        }
    }

    /** Вписываем картинку в слот с сохранением пропорций. */
    private int[] fit(int[] natural, int slotWidth, int slotHeight) {
        if (natural == null || natural[0] <= 0 || natural[1] <= 0) {
            return new int[]{slotWidth, slotHeight};
        }
        double scale = Math.min((double) slotWidth / natural[0], (double) slotHeight / natural[1]);
        scale = Math.min(scale, 1d);
        return new int[]{Math.max(1, (int) Math.round(natural[0] * scale)),
                Math.max(1, (int) Math.round(natural[1] * scale))};
    }

    /** Перевод ширины колонки из «символов» в пиксели (Calibri 11: 7 px на символ + 5 px полей). */
    private int columnPixels() {
        return COLUMN_CHARS * 7 + 5;
    }

    /** Пункты в пиксели при 96 dpi. */
    private int rowPixels() {
        return ROW_HEIGHT_POINTS * 96 / 72;
    }

    private int emu(int pixels) {
        return pixels * EMU_PER_PIXEL;
    }
}
