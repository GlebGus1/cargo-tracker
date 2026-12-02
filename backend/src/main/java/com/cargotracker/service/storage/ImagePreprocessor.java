package com.cargotracker.service.storage;

import com.cargotracker.exception.BusinessRuleException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Iterator;
import java.util.Locale;

/**
 * Сжатие и масштабирование фотографий перед сохранением на диск.
 *
 * Зачем: клиенты присылают снимки с телефонов 3000-4000 px, а их отдаём
 * мы каждому, кто открыл публичную ссылку трекинга. Ограничиваем ширину
 * 800 px и пересохраняем в JPEG с качеством ~85% — этого хватает для
 * просмотра в браузере и для миниатюры в Excel, а вес падает в 5-15 раз.
 *
 * Единый формат на выходе (JPEG) нужен не только ради экономии: так проще
 * вставлять миниатюры в Excel и не гадать о Content-Type на статике.
 */
@Component
@Slf4j
public class ImagePreprocessor {

    private static final String OUTPUT_FORMAT = "jpeg";
    private static final String OUTPUT_EXTENSION = "jpg";
    private static final float JPEG_QUALITY = 0.85f;

    private final StorageProperties properties;

    public ImagePreprocessor(StorageProperties properties) {
        this.properties = properties;
    }

    /**
     * Приводит изображение к нужному формату: уменьшает до maxWidth px
     * и пересохраняет. Если формат не читается стандартными средствами JDK
     * (например WEBP в Java 17), файл сохраняется как есть — пользователь
     * не должен терять фото из-за того, что браузер умеет больше, чем JVM.
     *
     * @param fallbackExtension расширение исходного файла (jpg/png/webp/...),
     *                          используется, если формат не распознан ImageIO
     */
    public ProcessedImage process(byte[] source, String fallbackExtension) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                log.debug("Формат изображения не распознаётся ImageIO — сохраняем без обработки");
                return ProcessedImage.notProcessed(source, fallbackExtension);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                String format = normalizeFormat(reader.getFormatName());
                ImageReadParam param = reader.getDefaultReadParam();
                // Для JPEG можно прочитать сразу уменьшенным (быстрее и меньше памяти).
                int maxWidth = properties.getMaxWidth();
                if ("jpeg".equals(format) && maxWidth > 0 && reader.getWidth(0) > maxWidth * 2) {
                    int factor = Math.max(1, reader.getWidth(0) / maxWidth);
                    param.setSourceSubsampling(factor, factor, 0, 0);
                }
                BufferedImage image = reader.read(0, param);
                return resizeAndEncode(image, format);
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            throw new BusinessRuleException("Файл не является корректным изображением: " + ex.getMessage());
        }
    }

    /**
     * Уменьшает пропорционально до maxWidth px и кодирует в JPEG.
     * PNG/GIF с прозрачностью сначала ложатся на белый фон, иначе JPEG-кодер
     * либо падает, либо отдаёт чёрный фон.
     */
    private ProcessedImage resizeAndEncode(BufferedImage image, String sourceFormat) {
        int maxWidth = properties.getMaxWidth();
        int sourceWidth = image.getWidth();
        int sourceHeight = image.getHeight();

        BufferedImage target = image;
        boolean resized = false;
        if (maxWidth > 0 && sourceWidth > maxWidth) {
            double scale = (double) maxWidth / (double) sourceWidth;
            int newHeight = Math.max(1, (int) Math.round(sourceHeight * scale));
            target = scale(image, maxWidth, newHeight);
            resized = true;
        }
        target = ensureRgb(target);
        if (!OUTPUT_FORMAT.equals(sourceFormat)) {
            log.debug("Фото пересохранено из {} в JPEG, {}x{}", sourceFormat, target.getWidth(), target.getHeight());
        }
        byte[] content = encode(target, OUTPUT_FORMAT);
        return new ProcessedImage(content, target.getWidth(), target.getHeight(), OUTPUT_EXTENSION, resized);
    }

    /** JPEG умеет работать только с RGB без альфа-канала — при необходимости перекладываем пиксели. */
    private BufferedImage ensureRgb(BufferedImage image) {
        if (image.getType() == BufferedImage.TYPE_INT_RGB) {
            return image;
        }
        return draw(image, image.getWidth(), image.getHeight());
    }

    /**
     * Масштабирование с линейной интерполяцией. При сильном уменьшении
     * идём ступенями (каждый шаг не более чем вдвое), иначе пропадают детали.
     */
    private BufferedImage scale(BufferedImage source, int width, int height) {
        BufferedImage current = source;
        while (current.getWidth() / 2 > width) {
            int stepWidth = Math.max(width, current.getWidth() / 2);
            int stepHeight = Math.max(height, (int) Math.round(
                    stepWidth * (double) current.getHeight() / current.getWidth()));
            current = draw(current, stepWidth, stepHeight);
        }
        return draw(current, width, height);
    }

    /** Перерисовка в RGB-буфер: белая подложка нужна, чтобы PNG с прозрачностью не почернел в JPEG. */
    private BufferedImage draw(BufferedImage source, int width, int height) {
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);
            g.drawImage(source, 0, 0, width, height, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private byte[] encode(BufferedImage image, String format) {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName(format);
        if (!writers.hasNext()) {
            throw new BusinessRuleException("Формат " + format + " не поддерживается для сохранения");
        }
        ImageWriter writer = writers.next();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(buffer)) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            // Качество сжатия по смыслу есть только у JPEG: у PNG свой набор параметров.
            if ("jpeg".equals(format) && param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(JPEG_QUALITY);
            }
            writer.write(null, new IIOImage(image, null, null), param);
            return buffer.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("Не удалось сжать изображение", ex);
        } finally {
            writer.dispose();
        }
    }

    /** ImageIO отдаёт «JPEG», «png», «jpg» — приводим к единому виду. */
    private String normalizeFormat(String formatName) {
        String value = formatName == null ? "" : formatName.toLowerCase(Locale.ROOT);
        return value.startsWith("jpg") ? "jpeg" : value;
    }
}
