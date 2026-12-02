package com.cargotracker.dto.batch;

import com.cargotracker.entity.BatchStatus;
import com.cargotracker.entity.PurchaseBatch;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Ответ по партии: поля партии + сводная стоимость (summary) + данные клиента.
 *
 * balanceDue — сколько клиент должен доплатить: себестоимость минус предоплата.
 * Отрицательным не бывает: переплату показываем нулём, она считается отдельно.
 */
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
        String clientCode,
        /** Токен публичной ссылки трекинга: фронт собирает из него /track/{token}. */
        String publicTrackingToken,
        BigDecimal prepaymentLocal,
        BigDecimal balanceDue,
        long itemsCount,
        long boxesCount,
        CostSummaryDto summary,
        Instant createdAt,
        Instant updatedAt
) {

    public static BatchResponse of(PurchaseBatch b, long itemsCount, long boxesCount, CostSummaryDto summary) {
        BigDecimal prepayment = b.getPrepaymentLocal() == null ? BigDecimal.ZERO : b.getPrepaymentLocal();
        BigDecimal total = summary == null || summary.totalCost() == null ? BigDecimal.ZERO : summary.totalCost();
        BigDecimal balance = total.subtract(prepayment).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        return new BatchResponse(
                b.getId(), b.getName(), b.getStatus(), b.getLocalCurrency(),
                b.getRateCnyToLocal(), b.getRateUsdToLocal(), crossRate(b), b.getCommissionPercent(),
                b.getComment(), b.getClientCode(), b.getPublicTrackingToken(),
                prepayment.setScale(2, RoundingMode.HALF_UP), balance,
                itemsCount, boxesCount, summary, b.getCreatedAt(), b.getUpdatedAt());
    }

    private static BigDecimal crossRate(PurchaseBatch b) {
        if (b.getRateUsdToLocal() == null || b.getRateUsdToLocal().signum() == 0) {
            return BigDecimal.ZERO;
        }
        return b.getRateCnyToLocal().divide(b.getRateUsdToLocal(), 6, java.math.RoundingMode.HALF_UP);
    }
}
