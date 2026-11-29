package com.cargotracker.dto.batch;

import com.cargotracker.entity.BatchStatus;
import com.cargotracker.entity.PurchaseBatch;

import java.math.BigDecimal;
import java.time.Instant;

/** Ответ по партии: поля партии + сводная стоимость (summary). */
public record BatchResponse(
        Long id,
        String name,
        BatchStatus status,
        String localCurrency,
        BigDecimal rateCnyToLocal,
        BigDecimal rateUsdToLocal,
        /** Производный кросс-курс CNY->USD, полезен для оценки закупки. */
        BigDecimal cnyToUsdRate,
        BigDecimal commissionPercent,
        String comment,
        long itemsCount,
        long boxesCount,
        CostSummaryDto summary,
        Instant createdAt,
        Instant updatedAt
) {

    public static BatchResponse of(PurchaseBatch b, long itemsCount, long boxesCount, CostSummaryDto summary) {
        return new BatchResponse(
                b.getId(), b.getName(), b.getStatus(), b.getLocalCurrency(),
                b.getRateCnyToLocal(), b.getRateUsdToLocal(), crossRate(b), b.getCommissionPercent(),
                b.getComment(), itemsCount, boxesCount, summary, b.getCreatedAt(), b.getUpdatedAt());
    }

    private static BigDecimal crossRate(PurchaseBatch b) {
        if (b.getRateUsdToLocal() == null || b.getRateUsdToLocal().signum() == 0) {
            return BigDecimal.ZERO;
        }
        return b.getRateCnyToLocal().divide(b.getRateUsdToLocal(), 6, java.math.RoundingMode.HALF_UP);
    }
}
