package com.cargotracker.service;

import com.cargotracker.dto.item.BatchItemRequest;
import com.cargotracker.dto.item.BatchItemResponse;
import com.cargotracker.entity.BatchItem;
import com.cargotracker.entity.CargoBox;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.exception.BusinessRuleException;
import com.cargotracker.exception.NotFoundException;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.repository.CargoBoxRepository;
import com.cargotracker.service.support.BatchAccessGuard;
import com.cargotracker.service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/**
 * Товарные позиции партии. После любого изменения пересчитывается
 * вся партия целиком — так карго-доли корректно «уезжают» из старой коробки в новую.
 */
@Service
@RequiredArgsConstructor
public class BatchItemService {

    private final BatchItemRepository batchItemRepository;
    private final CargoBoxRepository cargoBoxRepository;
    private final BatchAccessGuard accessGuard;
    private final CostCalculationService costCalculationService;
    private final FileStorageService fileStorageService;

    @Transactional
    public List<BatchItemResponse> list(Long userId, Long batchId) {
        accessGuard.requireBatch(batchId, userId);
        return batchItemRepository.findAllByBatchId(batchId).stream().map(BatchItemResponse::from).toList();
    }

    @Transactional
    public BatchItemResponse create(Long userId, Long batchId, BatchItemRequest request) {
        PurchaseBatch batch = accessGuard.requireBatch(batchId, userId);
        accessGuard.assertEditable(batch);

        BatchItem item = BatchItem.builder().batch(batch).quantity(1).build();
        applyRequest(item, request);
        item.setBox(resolveBox(batchId, userId, request.boxId()));
        BatchItem saved = batchItemRepository.save(item);
        costCalculationService.recalculateBatch(batchId);
        return BatchItemResponse.from(saved);
    }

    @Transactional
    public BatchItemResponse update(Long userId, Long itemId, BatchItemRequest request) {
        BatchItem item = requireItem(itemId, userId);
        PurchaseBatch batch = item.getBatch();
        accessGuard.assertEditable(batch);

        applyRequest(item, request);
        if (request.boxId() != null || item.getBox() != null) {
            item.setBox(resolveBox(batch.getId(), userId, request.boxId()));
        }
        batchItemRepository.save(item);
        costCalculationService.recalculateBatch(batch.getId());
        return BatchItemResponse.from(item);
    }

    @Transactional
    public void delete(Long userId, Long itemId) {
        BatchItem item = requireItem(itemId, userId);
        Long batchId = item.getBatch().getId();
        // Сначала стираем файлы на диске: список URL живёт только в этой транзакции.
        fileStorageService.deleteAll(item.getPhotoUrls() == null ? List.of() : item.getPhotoUrls());
        batchItemRepository.delete(item);
        costCalculationService.recalculateBatch(batchId);
    }

    private BatchItem requireItem(Long itemId, Long userId) {
        return batchItemRepository.findByIdAndUserId(itemId, userId)
                .orElseThrow(() -> new NotFoundException("Позиция " + itemId + " не найдена"));
    }

    /** Коробка должна принадлежать той же партии — иначе ломается распределение веса. */
    private CargoBox resolveBox(Long batchId, Long userId, Long boxId) {
        if (boxId == null) {
            return null;
        }
        CargoBox box = cargoBoxRepository.findByIdAndUserId(boxId, userId)
                .orElseThrow(() -> new NotFoundException("Коробка " + boxId + " не найдена"));
        if (!box.getBatch().getId().equals(batchId)) {
            throw new BusinessRuleException("Коробка " + box.getBoxNumber() + " относится к другой партии");
        }
        return box;
    }

    private void applyRequest(BatchItem item, BatchItemRequest request) {
        item.setName(request.name().trim());
        item.setSku(request.sku());
        item.setUnitPriceCny(request.unitPriceCny());
        item.setQuantity(request.quantity());
        item.setChinaShippingCny(request.chinaShippingCny());
        item.setWeightKgPerUnit(request.weightKgPerUnit());
        item.setUnitVolumeCbm(request.unitVolumeCbm() == null
                ? java.math.BigDecimal.ZERO.setScale(6, java.math.RoundingMode.HALF_UP)
                : request.unitVolumeCbm().setScale(6, java.math.RoundingMode.HALF_UP));
        item.setChinaTrackingNo(request.chinaTrackingNo());
        item.setComment(request.comment());
        // Учёт мест по накладной: «ожидалось / принято» (фронт показывает 2/5 и подсвечивает нехватку).
        item.setPackagesExpected(request.expectedOrDefault());
        item.setPackagesReceived(request.receivedOrDefault());
    }
}
