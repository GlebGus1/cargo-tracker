package com.cargotracker.service.storage;

import com.cargotracker.exception.BusinessRuleException;
import com.cargotracker.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Locale;
import java.util.UUID;

/**
 * Файловое хранилище фотографий партии на диске сервера.
 *
 * Схема раскладки: {app.upload-dir}/batches/{batchId}/{itemId}-{случайный}.jpg
 * Наружу отдаётся только относительный URL /api/files/batches/{batchId}/{файл} —
 * его отдаёт статический обработчик (см. WebConfig), а в БД хранится именно URL.
 *
 * Имя файла генерируем сами (UUID), поэтому исходное имя клиента в путь не попадает:
 * это главная защита от «прохода» за пределы каталога (path traversal).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FileStorageService {

    /** Префикс публичного URL; совпадает с маршрутом статического обработчика. */
    public static final String URL_PREFIX = "/api/files/";

    private static final String BUCKET = "batches";

    private final StorageProperties properties;
    private final ImagePreprocessor preprocessor;

    /**
     * Сохраняет загруженное фото позиции: проверяет тип и размер, сжимает
     * до 800 px по ширине и кладёт на диск.
     */
    public StoredPhoto store(Long batchId, Long itemId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Файл не передан или пуст");
        }
        if (file.getSize() > properties.getMaxSourceBytes()) {
            throw new BusinessRuleException("Файл больше "
                    + (properties.getMaxSourceBytes() / (1024 * 1024)) + " МБ");
        }
        String contentType = file.getContentType() == null
                ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!contentType.startsWith("image/")) {
            throw new BusinessRuleException("Можно загружать только изображения: JPG, PNG, WEBP, GIF");
        }

        byte[] source = readUploaded(file);
        ProcessedImage image = preprocessor.process(source, extensionOf(file.getOriginalFilename()));

        Path directory = batchDirectory(batchId);
        String fileName = itemId + "-" + UUID.randomUUID().toString().substring(0, 8) + "." + image.extension();
        Path target = directory.resolve(fileName).normalize();
        if (!target.startsWith(directory)) {
            throw new BusinessRuleException("Некорректное имя файла");
        }
        try {
            Files.createDirectories(directory);
            Files.write(target, image.content());
        } catch (IOException ex) {
            log.error("Не удалось записать файл {}", target, ex);
            throw new UncheckedIOException("Не удалось сохранить файл на сервере", ex);
        }
        String url = URL_PREFIX + BUCKET + "/" + batchId + "/" + fileName;
        log.debug("Сохранено фото {} ({} -> {} байт, processed={})", url, source.length,
                image.content().length, image.processed());
        return new StoredPhoto(url, image.width(), image.height());
    }

    /** Байты файла для вставки в Excel; если файла нет — 404, а не битый отчёт. */
    public byte[] readBytes(String url) {
        Path path = toPath(url);
        if (!Files.isReadable(path)) {
            throw new NotFoundException("Файл " + url + " не найден на сервере");
        }
        try {
            return Files.readAllBytes(path);
        } catch (IOException ex) {
            throw new UncheckedIOException("Не удалось прочитать файл " + url, ex);
        }
    }

    /** Есть ли файл на диске (для тихой проверки перед вставкой в отчёт). */
    public boolean exists(String url) {
        try {
            return Files.isReadable(toPath(url));
        } catch (BusinessRuleException ex) {
            return false;
        }
    }

    /** Удаляет файл по URL. Возвращает true, если файл существовал. */
    public boolean delete(String url) {
        try {
            return Files.deleteIfExists(toPath(url));
        } catch (IOException ex) {
            log.warn("Не удалось удалить файл {}: {}", url, ex.getMessage());
            return false;
        }
    }

    /** Пакетное удаление (позиция или партия удаляется — чистим диск от «сирот»). */
    public int deleteAll(Collection<String> urls) {
        int removed = 0;
        for (String url : urls) {
            if (url != null && delete(url)) {
                removed++;
            }
        }
        return removed;
    }

    /** Каталог партии: {uploadDir}/batches/{batchId}. batchId — Long, потому подмена пути исключена. */
    private Path batchDirectory(Long batchId) {
        return properties.root().resolve(BUCKET).resolve(String.valueOf(batchId)).normalize();
    }

    /** Превращает URL в путь внутри корня загрузок, не давая выйти за его пределы. */
    private Path toPath(String url) {
        if (url == null || !url.startsWith(URL_PREFIX)) {
            throw new BusinessRuleException("Некорректный путь к файлу: " + url);
        }
        Path root = properties.root();
        Path relative = root.getFileSystem().getPath(url.substring(URL_PREFIX.length()));
        Path absolute = root.resolve(relative).normalize();
        if (!absolute.startsWith(root)) {
            throw new BusinessRuleException("Путь к файлу выходит за пределы хранилища");
        }
        return absolute;
    }

    private byte[] readUploaded(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new BusinessRuleException("Не удалось прочитать загруженный файл");
        }
    }

    private String extensionOf(String originalName) {
        if (originalName == null) {
            return "jpg";
        }
        int dot = originalName.lastIndexOf('.');
        if (dot < 0 || dot == originalName.length() - 1) {
            return "jpg";
        }
        String extension = originalName.substring(dot + 1).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return extension.isBlank() ? "jpg" : extension;
    }
}
