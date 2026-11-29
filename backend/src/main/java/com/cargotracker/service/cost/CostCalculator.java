package com.cargotracker.service.cost;

import com.cargotracker.entity.BatchItem;
import com.cargotracker.entity.CargoBox;
import com.cargotracker.entity.PurchaseBatch;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Чистая математика себестоимости. Ни БД, ни Spring — только BigDecimal.
 * Благодаря этому расчёт можно тестировать как обычный unit-тест.
 *
 * Формула на позицию (всё в локальной валюте партии):
 *   goods      = unitPriceCny * qty * rateCny
 *   shipping   = chinaShippingCny * rateCny
 *   commission = (goodsCny + shippingCny) * commissionPercent / 100 * rateCny
 *   cargo      = доля коробки, распределённая пропорционально чистому весу позиции
 *   total      = goods + shipping + commission + cargo
 *   perUnit    = total / qty
 */
@Component
public class CostCalculator {

    /** Промежуточный масштаб: 10 знаков, чтобы не терять точность на делении. */
    public static final int CALC_SCALE = 10;
    /** Финальный масштаб денег: 2 знака, округление HALF_UP (как в кассе). */
    public static final int MONEY_SCALE = 2;
    public static final int WEIGHT_SCALE = 3;

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    public static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    /** Итог расчёта одной позиции, все суммы уже округлены до 2 знаков. */
    public record ItemCosting(
            BigDecimal goodsCost,
            BigDecimal chinaShippingCost,
            BigDecimal buyerCommissionCost,
            BigDecimal cargoCost,
            BigDecimal totalCost,
            BigDecimal costPerUnit,
            BigDecimal cargoCostPerUnit
    ) {
    }

    /** Стоимость карго-доставки коробки в USD: вес брутто * тариф + упаковка + страховка. */
    public BigDecimal boxCargoCostUsd(CargoBox box) {
        BigDecimal freight = nz(box.getGrossWeightKg()).multiply(nz(box.getTariffPerKgUsd()))
                .setScale(CALC_SCALE, RoundingMode.HALF_UP);
        return freight.add(nz(box.getPackingUsd())).add(nz(box.getInsuranceUsd()))
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /** Перевод суммы из USD в локальную валюту партии. */
    public BigDecimal usdToLocal(BigDecimal amountUsd, BigDecimal rateUsdToLocal) {
        return nz(amountUsd).multiply(nz(rateUsdToLocal)).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /** Чистый вес позиции: вес 1 шт. * количество. */
    public BigDecimal netWeight(BatchItem item) {
        return nz(item.getWeightKgPerUnit()).multiply(BigDecimal.valueOf(item.getQuantity()))
                .setScale(WEIGHT_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Делит стоимость коробки между позициями пропорционально их чистому весу.
     * Если вес у всех позиций нулевой (например, вес ещё не заполнен), делим
     * пропорционально количеству, чтобы стоимость доставки не «терялась».
     *
     * @return map: id позиции -> её денежная доля коробки (округлена до копеек)
     */
    public Map<Long, BigDecimal> splitBoxCostLocal(BigDecimal boxCostLocal, List<BatchItem> boxItems) {
        Map<Long, BigDecimal> shares = new LinkedHashMap<>();
        if (boxItems == null || boxItems.isEmpty()) {
            return shares;
        }
        BigDecimal weightBase = boxItems.stream().map(this::netWeight).reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean byWeight = weightBase.signum() > 0;
        int quantityBase = byWeight ? 0 : boxItems.stream().mapToInt(BatchItem::getQuantity).sum();
        BigDecimal cost = nz(boxCostLocal);

        for (BatchItem item : boxItems) {
            BigDecimal share;
            if (byWeight) {
                share = cost.multiply(netWeight(item)).divide(weightBase, CALC_SCALE, RoundingMode.HALF_UP)
                        .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            } else if (quantityBase > 0) {
                share = cost.multiply(BigDecimal.valueOf(item.getQuantity()))
                        .divide(BigDecimal.valueOf(quantityBase), CALC_SCALE, RoundingMode.HALF_UP)
                        .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            } else {
                share = ZERO_MONEY;
            }
            shares.put(item.getId(), share);
        }
        return shares;
    }

    /** Полный расчёт позиции с учётом доли карго. */
    public ItemCosting costItem(BatchItem item, PurchaseBatch batch, BigDecimal boxCostShareLocal) {
        int qty = item.getQuantity() == null || item.getQuantity() <= 0 ? 1 : item.getQuantity();
        BigDecimal rateCny = nz(batch.getRateCnyToLocal());

        BigDecimal goodsCny = nz(item.getUnitPriceCny()).multiply(BigDecimal.valueOf(qty));
        BigDecimal shippingCny = nz(item.getChinaShippingCny());
        BigDecimal commissionCny = goodsCny.add(shippingCny)
                .multiply(nz(batch.getCommissionPercent()))
                .divide(HUNDRED, CALC_SCALE, RoundingMode.HALF_UP);

        BigDecimal goods = goodsCny.multiply(rateCny).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal shipping = shippingCny.multiply(rateCny).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal commission = commissionCny.multiply(rateCny).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal cargo = nz(boxCostShareLocal).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        BigDecimal total = goods.add(shipping).add(commission).add(cargo);
        return new ItemCosting(goods, shipping, commission, cargo, total,
                divide(total, qty), divide(cargo, qty));
    }

    /** Безопасное деление с округлением до копеек (quantity всегда >= 1, но проверяемся). */
    public BigDecimal divide(BigDecimal amount, int divisor) {
        if (divisor <= 0) {
            return ZERO_MONEY;
        }
        return nz(amount).divide(BigDecimal.valueOf(divisor), MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /** null -> BigDecimal.ZERO: страхует от NPE в расчётах и упрощает тесты. */
    public static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private BigDecimal nz(BigDecimal value) {
        return zeroIfNull(value);
    }
}
