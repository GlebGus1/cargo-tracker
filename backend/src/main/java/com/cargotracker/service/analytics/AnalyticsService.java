package com.cargotracker.service.analytics;

import com.cargotracker.dto.analytics.AnalyticsSummaryDto;
import com.cargotracker.entity.BatchStatus;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.repository.CargoBoxRepository;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.repository.projection.StatusCount;
import com.cargotracker.repository.projection.UserBatchTotals;
import com.cargotracker.repository.projection.UserBoxTotals;
import com.cargotracker.repository.projection.UserItemTotals;
import com.cargotracker.service.cost.CostCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Аналитика пользователя: сколько отправлено, сколько потрачено и какие
 * средние ставки получились.
 *
 * Всё собирается четырьмя агрегирующими запросами (партии, статусы, позиции,
 * коробки) — партии в память не грузим, иначе аналитика «поехала» бы памятью
 * на десятках тысяч строк.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AnalyticsService {

    private static final int MONEY_SCALE = 2;
    private static final int RATE_SCALE = 4;

    private final PurchaseBatchRepository purchaseBatchRepository;
    private final BatchItemRepository batchItemRepository;
    private final CargoBoxRepository cargoBoxRepository;

    public AnalyticsSummaryDto summary(Long userId) {
        UserBatchTotals batches = purchaseBatchRepository.readUserTotals(userId);
        UserItemTotals items = batchItemRepository.readUserTotals(userId);
        UserBoxTotals boxes = cargoBoxRepository.readUserTotals(userId);
        Map<String, Long> byStatus = statusBreakdown(userId);

        BigDecimal netWeight = zeroIfNull(items.getNetWeight());
        BigDecimal grossWeight = zeroIfNull(boxes.getGrossWeight());
        BigDecimal netVolume = zeroIfNull(items.getNetVolume());
        BigDecimal boxVolume = zeroIfNull(boxes.getVolume());
        BigDecimal goods = zeroIfNull(items.getGoods());
        BigDecimal shipping = zeroIfNull(items.getChinaShipping());
        BigDecimal commission = zeroIfNull(items.getCommission());
        BigDecimal cargo = zeroIfNull(items.getCargo());
        BigDecimal cargoUsd = zeroIfNull(boxes.getCargoUsd());
        BigDecimal total = zeroIfNull(items.getTotalCost());
        BigDecimal prepayment = zeroIfNull(batches.getPrepayment());

        return new AnalyticsSummaryDto(
                batches.getBatchesCount(), byStatus,
                (int) items.getItemsCount(), (int) boxes.getBoxesCount(),
                scale(netWeight, 3), scale(grossWeight, 3), scale(netVolume, 6), scale(boxVolume, 6),
                scale(goods, MONEY_SCALE), scale(shipping, MONEY_SCALE), scale(commission, MONEY_SCALE),
                scale(cargo, MONEY_SCALE), scale(total, MONEY_SCALE),
                scale(prepayment, MONEY_SCALE),
                scale(total.subtract(prepayment).max(BigDecimal.ZERO), MONEY_SCALE),
                scale(prepayment.subtract(total).max(BigDecimal.ZERO), MONEY_SCALE),
                scale(cargoUsd, MONEY_SCALE),
                divide(cargoUsd, grossWeight, RATE_SCALE),
                divide(cargo, grossWeight, RATE_SCALE),
                divide(cargo, boxVolume, RATE_SCALE),
                divide(total, netWeight, RATE_SCALE),
                intOrZero(items.getPackagesExpected()), intOrZero(items.getPackagesReceived()),
                currencies(userId));
    }

    /**
     * Распределение партий по статусам: пустые статусы тоже отдаём нулями,
     * чтобы фронтенд мог нарисовать полную шкалу без догадок.
     */
    private Map<String, Long> statusBreakdown(Long userId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (BatchStatus status : BatchStatus.values()) {
            counts.put(status.name(), 0L);
        }
        for (StatusCount row : purchaseBatchRepository.countByUserGroupByStatus(userId)) {
            if (row.getStatus() != null) {
                counts.put(row.getStatus().name(), row.getQuantity());
            }
        }
        return counts;
    }

    private List<String> currencies(Long userId) {
        return purchaseBatchRepository.findDistinctCurrenciesByUserId(userId);
    }

    /** Деление «без падений»: нулевой вес или объём дают ставку 0, а не ArithmeticException. */
    private BigDecimal divide(BigDecimal value, BigDecimal divisor, int scale) {
        if (value == null || divisor == null || divisor.signum() == 0) {
            return BigDecimal.ZERO.setScale(scale, RoundingMode.HALF_UP);
        }
        return value.divide(divisor, scale, RoundingMode.HALF_UP);
    }

    private BigDecimal scale(BigDecimal value, int scale) {
        return zeroIfNull(value).setScale(scale, RoundingMode.HALF_UP);
    }

    private BigDecimal zeroIfNull(BigDecimal value) {
        return CostCalculator.zeroIfNull(value);
    }

    private int intOrZero(BigDecimal value) {
        return value == null ? 0 : value.setScale(0, RoundingMode.HALF_UP).intValue();
    }
}
