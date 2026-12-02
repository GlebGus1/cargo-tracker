package com.cargotracker.service;

import com.cargotracker.dto.batch.BatchRequest;
import com.cargotracker.dto.batch.BatchResponse;
import com.cargotracker.dto.batch.CostSummaryDto;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.entity.User;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.repository.CargoBoxRepository;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.repository.UserRepository;
import com.cargotracker.exception.NotFoundException;
import com.cargotracker.service.support.BatchAccessGuard;
import com.cargotracker.service.support.PlanAccessPolicy;
import com.cargotracker.service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/**
 * CRUD партий закупки. Любое изменение сразу запускает пересчёт себестоимости,
 * потому что курсы валют и комиссия байера влияют на каждую позицию партии.
 */
@Service
@RequiredArgsConstructor
public class PurchaseBatchService {

    private final PurchaseBatchRepository purchaseBatchRepository;
    private final BatchItemRepository batchItemRepository;
    private final CargoBoxRepository cargoBoxRepository;
    private final UserRepository userRepository;
    private final BatchAccessGuard accessGuard;
    private final CostCalculationService costCalculationService;
    private final FileStorageService fileStorageService;
    private final PlanAccessPolicy planAccessPolicy;

    @Transactional
    public BatchResponse create(Long userId, BatchRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
        // Ограничение тарифа: на FREE можно завести только app.plan.free-batch-limit партий.
        // Проверку делаем ДО сохранения, иначе «лишняя» партия уже попала бы в БД.
        planAccessPolicy.assertBatchCreationAllowed(userId);

        PurchaseBatch batch = PurchaseBatch.builder()
                .user(user)
                .name(request.name().trim())
                .status(request.status())
                .localCurrency(request.localCurrency().trim().toUpperCase())
                .rateCnyToLocal(request.rateCnyToLocal())
                .rateUsdToLocal(request.rateUsdToLocal())
                .commissionPercent(request.commissionPercent())
                .comment(request.comment())
                .clientCode(request.clientCodeOrEmpty())
                .prepaymentLocal(request.prepaymentOrZero())
                .build();
        PurchaseBatch saved = purchaseBatchRepository.save(batch);
        costCalculationService.recalculateBatch(saved.getId());
        return toResponse(saved);
    }

    @Transactional
    public BatchResponse update(Long userId, Long batchId, BatchRequest request) {
        PurchaseBatch batch = accessGuard.requireBatch(batchId, userId);
        batch.setName(request.name().trim());
        batch.setStatus(request.status());
        batch.setLocalCurrency(request.localCurrency().trim().toUpperCase());
        batch.setRateCnyToLocal(request.rateCnyToLocal());
        batch.setRateUsdToLocal(request.rateUsdToLocal());
        batch.setCommissionPercent(request.commissionPercent());
        batch.setComment(request.comment());
        batch.setClientCode(request.clientCodeOrEmpty());
        batch.setPrepaymentLocal(request.prepaymentOrZero());
        // Старые партии (созданные до появления публичных ссылок) получают токен здесь.
        batch.ensureTrackingToken();
        purchaseBatchRepository.save(batch);
        costCalculationService.recalculateBatch(batchId);
        return toResponse(batch);
    }

    @Transactional
    public void delete(Long userId, Long batchId) {
        PurchaseBatch batch = accessGuard.requireBatch(batchId, userId);
        List<String> photoUrls = batchItemRepository.findPhotoUrlsByBatchId(batchId);
        fileStorageService.deleteAll(photoUrls);
        batchItemRepository.deleteAll(batchItemRepository.findAllByBatchId(batchId));
        cargoBoxRepository.deleteAll(cargoBoxRepository.findByBatchIdOrderByIdAsc(batchId));
        purchaseBatchRepository.delete(batch);
    }

    /** Чтение одной партии: перед отдачей делаем пересчёт — данные гарантированно свежие. */
    @Transactional
    public BatchResponse get(Long userId, Long batchId) {
        PurchaseBatch batch = accessGuard.requireBatch(batchId, userId);
        costCalculationService.recalculateBatch(batchId);
        batch.ensureTrackingToken();
        return toResponse(batch);
    }

    /** Список партий: пересчёт не делаем, используем уже сохранённые результаты. */
    @Transactional(readOnly = true)
    public List<BatchResponse> list(Long userId) {
        return purchaseBatchRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    private BatchResponse toResponse(PurchaseBatch batch) {
        CostSummaryDto summary = costCalculationService.summaryOf(batch.getId());
        return BatchResponse.of(batch,
                batchItemRepository.countByBatchId(batch.getId()),
                cargoBoxRepository.countByBatchId(batch.getId()),
                summary);
    }
}
