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
 * Благодаря этому формулу можно менять и тестировать как обычный unit-тест.
 *
 * Стоимость карго-коробки (база считается в USD):
 *   BY_WEIGHT: freight = grossWeightKg * tariffUsd   (тариф $ за кг)
 *   BY_VOLUME: freight = volumeCbm     * tariffUsd   (тариф $ за м³)
 *   boxTotal   = freight + packingUsd + insuranceUsd
 *
 * Позиция (все деньги — в локальной валюте партии):
 *   goods      = unitPriceCny * qty * rateCny
 *   shipping   = chinaShippingCny * rateCny
 *   commission = (goodsCny + shippingCny) * commissionPercent / 100 * rateCny
 *   cargo      = доля коробки, распределённая по чистому весу (BY_WEIGHT)
 *                или по чистому объёму (BY_VOLUME) позиции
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
    public static final int VOLUME_SCALE = 6;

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

    /**
     * Полная стоимость карго-доставки коробки в USD:
     * база тарификации (вес брутто либо объём) * тариф + упаковка + страховка.
     */
    public BigDecimal boxCargoCostUsd(CargoBox box) {
        return boxFreightUsd(box).add(nz(box.getPackingUsd())).add(nz(box.getInsuranceUsd()))
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * База фрахта в USD без упаковки и страховки:
     * grossWeightKg * тариф при BY_WEIGHT, volumeCbm * тариф при BY_VOLUME.
     */
    public BigDecimal boxFreightUsd(CargoBox box) {
        BigDecimal base = box.isChargedByVolume() ? nz(box.getVolumeCbm()) : nz(box.getGrossWeightKg());
        return base.multiply(nz(box.getTariffPerKgUsd())).setScale(CALC_SCALE, RoundingMode.HALF_UP);
    }

    /** Плотность коробки, кг/м³ (0, если объём не задан — деления на ноль не будет). */
    public BigDecimal boxDensityKgPerCbm(CargoBox box) {
        return box.getDensityKgPerCbm();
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

    /** Чистый объём позиции, м³: объём 1 шт. * количество. */
    public BigDecimal netVolume(BatchItem item) {
        return nz(item.getUnitVolumeCbm()).multiply(BigDecimal.valueOf(item.getQuantity()))
                .setScale(VOLUME_SCALE, RoundingMode.HALF_UP);
    }

    /** Деление стоимости коробки по классике — пропорционально чистому весу. */
    public Map<Long, BigDecimal> splitBoxCostLocal(BigDecimal boxCostLocal, List<BatchItem> boxItems) {
        return splitBoxCostLocal(null, boxCostLocal, boxItems);
    }

    /**
     * Делит стоимость коробки между позициями с учётом типа тарификации коробки:
     * BY_VOLUME — пропорционально чистому объёму (unitVolumeCbm * quantity),
     * BY_WEIGHT — пропорционально чистому весу (weightKgPerUnit * quantity).
     * Если базы нет (объём у всех позиций нулевой), включается fallback
     * вес -> количество, чтобы стоимость доставки не «терялась»
     * и никогда не возникало деления на ноль.
     *
     * @return map: id позиции -> её денежная доля коробки (округлена до копеек)
     */
    public Map<Long, BigDecimal> splitBoxCostLocal(CargoBox box, BigDecimal boxCostLocal, List<BatchItem> boxItems) {
        Map<Long, BigDecimal> shares = new LinkedHashMap<>();
        if (boxItems == null || boxItems.isEmpty()) {
            return shares;
        }
        BigDecimal cost = nz(boxCostLocal);
        BigDecimal volumeBase = boxItems.stream().map(this::netVolume).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal weightBase = boxItems.stream().map(this::netWeight).reduce(BigDecimal.ZERO, BigDecimal::add);
        int quantityBase = boxItems.stream().mapToInt(BatchItem::getQuantity).sum();

        boolean byVolume = box != null && box.isChargedByVolume() && volumeBase.signum() > 0;
        boolean byWeight = !byVolume && weightBase.signum() > 0;

        for (BatchItem item : boxItems) {
            BigDecimal share;
            if (byVolume) {
                share = proportional(cost, netVolume(item), volumeBase);
            } else if (byWeight) {
                share = proportional(cost, netWeight(item), weightBase);
            } else if (quantityBase > 0) {
                share = proportional(cost, BigDecimal.valueOf(item.getQuantity()), BigDecimal.valueOf(quantityBase));
            } else {
                share = ZERO_MONEY;
            }
            shares.put(item.getId(), share);
        }
        return shares;
    }

    /** Доля = сумма * (мера позиции / общая база); base > 0 гарантирован вызывающим кодом. */
    private BigDecimal proportional(BigDecimal total, BigDecimal measure, BigDecimal base) {
        return total.multiply(measure).divide(base, CALC_SCALE, RoundingMode.HALF_UP)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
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
