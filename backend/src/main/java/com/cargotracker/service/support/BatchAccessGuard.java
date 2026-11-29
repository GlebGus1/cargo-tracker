package com.cargotracker.service.support;

import com.cargotracker.entity.BatchStatus;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.exception.BusinessRuleException;
import com.cargotracker.exception.NotFoundException;
import com.cargotracker.repository.PurchaseBatchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.EnumSet;

/**
 * Общая проверка прав доступа к партии.
 *
 * Ключевой момент изоляции данных: поиск всегда идёт по паре (id, userId).
 * Если чужая партия — отдаём 404, а не 403, чтобы не «стучать», что такая запись существует.
 */
@Component
@RequiredArgsConstructor
public class BatchAccessGuard {

    private static final EnumSet<BatchStatus> READ_ONLY_STATUSES =
            EnumSet.of(BatchStatus.CLOSED, BatchStatus.CANCELLED);

    private final PurchaseBatchRepository purchaseBatchRepository;

    public PurchaseBatch requireBatch(Long batchId, Long userId) {
        return purchaseBatchRepository.findByIdAndUserId(batchId, userId)
                .orElseThrow(() -> new NotFoundException("Партия " + batchId + " не найдена"));
    }

    /** Закрытую и отменённую партию нельзя менять — иначе «плывёт» уже зафиксированная себестоимость. */
    public void assertEditable(PurchaseBatch batch) {
        if (READ_ONLY_STATUSES.contains(batch.getStatus())) {
            throw new BusinessRuleException(
                    "Партия в статусе " + batch.getStatus() + " доступна только для чтения");
        }
    }
}
