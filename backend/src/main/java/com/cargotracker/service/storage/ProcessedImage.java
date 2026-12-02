package com.cargotracker.service.storage;

/**
 * Результат обработки фотографии: байты, которые пойдут на диск, и метаданные.
 *
 * @param content   готовые байты файла
 * @param width     ширина после обработки, px (0, если изображение не читалось)
 * @param height    высота после обработки, px
 * @param format    формат записи: jpeg / png / исходное расширение
 * @param processed false — файл сохранили как есть (формат не умеем перекодировать)
 */
public record ProcessedImage(byte[] content, int width, int height, String format, boolean processed) {

    /** Файл не трогали: оставляем исходное расширение, чтобы его отдавал браузер. */
    static ProcessedImage notProcessed(byte[] content, String fallbackExtension) {
        return new ProcessedImage(content, 0, 0, safe(fallbackExtension), false);
    }

    /** Расширение для имени файла на диске. */
    public String extension() {
        return "jpeg".equals(format) ? "jpg" : safe(format);
    }

    private static String safe(String value) {
        if (value == null || value.isBlank()) {
            return "jpg";
        }
        String cleaned = value.toLowerCase().replaceAll("[^a-z0-9]", "");
        return cleaned.isBlank() ? "jpg" : cleaned;
    }
}
