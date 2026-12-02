package com.cargotracker.service.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Настройки хранилища загружаемых фотографий.
 *
 * Значения берутся из application.properties и переносятся в Docker переменной
 * APP_UPLOAD_DIR, чтобы каталог можно было смонтировать томом.
 */
@Component
public class StorageProperties {

    /** Куда кладём файлы. По умолчанию — ./uploads рядом с jar (локальная разработка). */
    private final String uploadDir;

    /** Максимальная ширина сохраняемого изображения, px (требование: сжимать до 800px). */
    private final int maxWidth;

    /** Максимальный размер загружаемого файла до обработки, байт. */
    private final long maxSourceBytes;

    /** Сколько фотографий храним у одной позиции. */
    private final int maxPhotosPerItem;

    public StorageProperties(@Value("${app.upload-dir:./uploads}") String uploadDir,
                             @Value("${app.photo.max-width:800}") int maxWidth,
                             @Value("${app.photo.max-source-bytes:10485760}") long maxSourceBytes,
                             @Value("${app.photo.max-per-item:12}") int maxPhotosPerItem) {
        this.uploadDir = uploadDir;
        this.maxWidth = maxWidth;
        this.maxSourceBytes = maxSourceBytes;
        this.maxPhotosPerItem = maxPhotosPerItem;
    }

    /** Абсолютный путь корня загрузок: все операции идут только внутри этого каталога. */
    public Path root() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public int getMaxWidth() {
        return maxWidth;
    }

    public long getMaxSourceBytes() {
        return maxSourceBytes;
    }

    public int getMaxPhotosPerItem() {
        return maxPhotosPerItem;
    }
}
