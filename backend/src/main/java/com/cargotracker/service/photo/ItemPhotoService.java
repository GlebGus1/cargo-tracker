package com.cargotracker.service.photo;

import com.cargotracker.dto.item.BatchItemResponse;
import com.cargotracker.entity.BatchItem;
import com.cargotracker.exception.BusinessRuleException;
import com.cargotracker.exception.NotFoundException;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.service.storage.FileStorageService;
import com.cargotracker.service.storage.StorageProperties;
import com.cargotracker.service.storage.StoredPhoto;
import com.cargotracker.service.support.BatchAccessGuard;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

/**
 * Фотофиксация позиции: фото товара, фото накладной, фото на весах.
 *
 * В БД живёт только список относительных URL (таблица batch_item_photos),
 * файлы — на диске. Порядок списка важен: первую фотографию вставляем в Excel.
 * Права проверяем так же, как для позиции: доступ к фото есть только у владельца партии.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ItemPhotoService {

    private final BatchItemRepository batchItemRepository;
    private final BatchAccessGuard accessGuard;
    private final FileStorageService fileStorageService;
    private final StorageProperties storageProperties;

    /** Загружает одно или несколько фото позиции и возвращает обновлённую позицию. */
    @Transactional
    public BatchItemResponse upload(Long userId, Long itemId, List<MultipartFile> files) {
        BatchItem item = requireItem(itemId, userId);
        accessGuard.assertEditable(item.getBatch());
        if (files == null || files.isEmpty()) {
            throw new BusinessRuleException("Файл не передан: используйте поле «file» или «files»");
        }

        List<String> urls = new ArrayList<>(currentPhotos(item));
        if (urls.size() + files.size() > storageProperties.getMaxPhotosPerItem()) {
            throw new BusinessRuleException("Максимум " + storageProperties.getMaxPhotosPerItem()
                    + " фото на одну позицию");
        }
        for (MultipartFile file : files) {
            StoredPhoto stored = fileStorageService.store(item.getBatch().getId(), item.getId(), file);
            urls.add(stored.url());
        }
        item.setPhotoUrls(urls);
        batchItemRepository.save(item);
        log.debug("Позиция {}: добавлено {} фото, всего {}", itemId, files.size(), urls.size());
        return BatchItemResponse.from(item);
    }

    /**
     * Удаляет фото. Если url не передан — удаляет все фотографии позиции
     * (файлы на диске тоже стираем, чтобы не копить мусор).
     */
    @Transactional
    public BatchItemResponse deletePhoto(Long userId, Long itemId, String url) {
        BatchItem item = requireItem(itemId, userId);
        accessGuard.assertEditable(item.getBatch());

        List<String> urls = new ArrayList<>(currentPhotos(item));
        if (url == null || url.isBlank()) {
            fileStorageService.deleteAll(urls);
            urls.clear();
        } else {
            List<String> cleaned = urls.stream()
                    .filter(candidate -> !candidate.equals(url))
                    .toList();
            if (cleaned.size() == urls.size()) {
                throw new NotFoundException("Фото " + url + " не найдено у позиции " + itemId);
            }
            fileStorageService.delete(url);
            urls = new ArrayList<>(cleaned);
        }
        item.setPhotoUrls(urls);
        batchItemRepository.save(item);
        return BatchItemResponse.from(item);
    }

    /** Позиция + проверка, что партия ещё доступна для правки. */
    private BatchItem requireItem(Long itemId, Long userId) {
        return batchItemRepository.findByIdAndUserId(itemId, userId)
                .orElseThrow(() -> new NotFoundException("Позиция " + itemId + " не найдена"));
    }

    /** Ленивая коллекция безопасно читается только внутри транзакции — отсюда и хелпер. */
    private List<String> currentPhotos(BatchItem item) {
        return item.getPhotoUrls() == null ? List.of() : item.getPhotoUrls();
    }
}
