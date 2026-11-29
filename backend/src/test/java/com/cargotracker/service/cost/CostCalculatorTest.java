package com.cargotracker.service.cost;

import com.cargotracker.entity.BatchItem;
import com.cargotracker.entity.CargoBox;
import com.cargotracker.entity.PurchaseBatch;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Тесты чистой математики расчёта. Spring здесь не нужен —
 * именно поэтому формулу можно менять, не боясь что-то сломать.
 */
class CostCalculatorTest {

    private final CostCalculator calculator = new CostCalculator();

    @Test
    @DisplayName("Стоимость коробки = вес брутто * тариф + упаковка + страховка")
    void boxCargoCostUsd() {
        CargoBox box = box("BOX-1", "20.000", "4.00", "5.00", "10.00");

        assertThat(calculator.boxCargoCostUsd(box)).isEqualByComparingTo("95.00");
    }

    @Test
    @DisplayName("Пересчёт USD в локальную валюту с округлением HALF_UP")
    void usdToLocal() {
        assertThat(calculator.usdToLocal(new BigDecimal("95.005"), new BigDecimal("100")))
                .isEqualByComparingTo("9500.50");
    }

    @Test
    @DisplayName("Карго делится между позициями пропорционально чистому весу")
    void splitByNetWeight() {
        BatchItem light = item("A", "0.500", 10);
        BatchItem heavy = item("B", "3.000", 5);

        Map<Long, BigDecimal> shares = calculator.splitBoxCostLocal(
                new BigDecimal("9500.00"), List.of(light, heavy));

        assertThat(shares.get(light.getId())).isEqualByComparingTo("2375.00");
        assertThat(shares.get(heavy.getId())).isEqualByComparingTo("7125.00");
        assertThat(shares.values()).allSatisfy(v -> assertThat(v).isGreaterThan(BigDecimal.ZERO));
    }

    @Test
    @DisplayName("Если вес не указан — карго делится по количеству, а не теряется")
    void splitByQuantityWhenWeightIsUnknown() {
        BatchItem first = item("A", "0.000", 3);
        BatchItem second = item("B", "0.000", 1);

        Map<Long, BigDecimal> shares = calculator.splitBoxCostLocal(
                new BigDecimal("100.00"), List.of(first, second));

        assertThat(shares.get(first.getId())).isEqualByComparingTo("75.00");
        assertThat(shares.get(second.getId())).isEqualByComparingTo("25.00");
    }

    @Test
    @DisplayName("В пустой коробке делить нечего")
    void splitEmptyBox() {
        assertThat(calculator.splitBoxCostLocal(new BigDecimal("100.00"), List.of())).isEmpty();
    }

    @Test
    @DisplayName("Себестоимость позиции = товар + доставка КНР + комиссия + карго")
    void costItemFullFormula() {
        PurchaseBatch batch = batch("12.000000", "100.000000", "5.0000");
        BatchItem item = item("Чехол", "0.500", 10);
        item.setUnitPriceCny(new BigDecimal("30.0000"));
        item.setChinaShippingCny(new BigDecimal("100.0000"));

        CostCalculator.ItemCosting costing = calculator.costItem(item, batch, new BigDecimal("2375.00"));

        assertThat(costing.goodsCost()).isEqualByComparingTo("3600.00");
        assertThat(costing.chinaShippingCost()).isEqualByComparingTo("1200.00");
        assertThat(costing.buyerCommissionCost()).isEqualByComparingTo("240.00");
        assertThat(costing.cargoCost()).isEqualByComparingTo("2375.00");
        assertThat(costing.totalCost()).isEqualByComparingTo("7415.00");
        assertThat(costing.costPerUnit()).isEqualByComparingTo("741.50");
        assertThat(costing.cargoCostPerUnit()).isEqualByComparingTo("237.50");
    }

    @Test
    @DisplayName("Безопасное деление: ноль в делителе не роняет расчёт")
    void safeDivision() {
        assertThat(calculator.divide(new BigDecimal("100.00"), 0)).isEqualByComparingTo("0.00");
        assertThat(calculator.divide(new BigDecimal("100.00"), 3)).isEqualByComparingTo("33.33");
    }

    private BatchItem item(String name, String weightPerUnit, int quantity) {
        return BatchItem.builder()
                .id(name.hashCode() * 31L)
                .name(name)
                .quantity(quantity)
                .weightKgPerUnit(new BigDecimal(weightPerUnit))
                .unitPriceCny(BigDecimal.ONE)
                .chinaShippingCny(BigDecimal.ZERO)
                .build();
    }

    private CargoBox box(String number, String gross, String tariff, String packing, String insurance) {
        return CargoBox.builder()
                .boxNumber(number)
                .grossWeightKg(new BigDecimal(gross))
                .tariffPerKgUsd(new BigDecimal(tariff))
                .packingUsd(new BigDecimal(packing))
                .insuranceUsd(new BigDecimal(insurance))
                .build();
    }

    private PurchaseBatch batch(String rateCny, String rateUsd, String commission) {
        return PurchaseBatch.builder()
                .rateCnyToLocal(new BigDecimal(rateCny))
                .rateUsdToLocal(new BigDecimal(rateUsd))
                .commissionPercent(new BigDecimal(commission))
                .build();
    }
}
