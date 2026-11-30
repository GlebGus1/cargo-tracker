package com.cargotracker.service.cost;

import com.cargotracker.entity.BatchItem;
import com.cargotracker.entity.BillingType;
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
    @DisplayName("BY_WEIGHT: стоимость коробки = вес брутто * тариф + упаковка + страховка")
    void boxCargoCostUsdByWeight() {
        CargoBox box = box("BOX-1", "20.000", "4.00", "5.00", "10.00");

        assertThat(calculator.boxFreightUsd(box)).isEqualByComparingTo("80.00");
        assertThat(calculator.boxCargoCostUsd(box)).isEqualByComparingTo("95.00");
    }

    @Test
    @DisplayName("BY_VOLUME: база тарифа — объём м³, а не вес")
    void boxCargoCostUsdByVolume() {
        CargoBox box = CargoBox.builder()
                .boxNumber("BOX-V1")
                .billingType(BillingType.BY_VOLUME)
                .grossWeightKg(new BigDecimal("20.000"))
                .volumeCbm(new BigDecimal("0.8000"))
                .tariffPerKgUsd(new BigDecimal("120.0000"))   // $/м³
                .packingUsd(new BigDecimal("5.00"))
                .insuranceUsd(new BigDecimal("10.00"))
                .build();

        // 0.8 м³ * 120 $ = 96 $; + 5 $ + 10 $ = 111 $
        assertThat(calculator.boxFreightUsd(box)).isEqualByComparingTo("96.00");
        assertThat(calculator.boxCargoCostUsd(box)).isEqualByComparingTo("111.00");
    }

    @Test
    @DisplayName("BY_VOLUME без объёма не роняет расчёт: база 0, платим только упаковку и страховку")
    void byVolumeWithoutVolumeIsSafe() {
        CargoBox box = CargoBox.builder()
                .boxNumber("BOX-V2")
                .billingType(BillingType.BY_VOLUME)
                .grossWeightKg(new BigDecimal("20.000"))
                .tariffPerKgUsd(new BigDecimal("120.0000"))
                .packingUsd(new BigDecimal("5.00"))
                .insuranceUsd(new BigDecimal("10.00"))
                .build();

        assertThat(calculator.boxCargoCostUsd(box)).isEqualByComparingTo("15.00");
    }

    @Test
    @DisplayName("Плотность = вес брутто / объём, при объёме 0 — ноль (деления на ноль нет)")
    void densityAndZeroVolumeGuard() {
        CargoBox withVolume = CargoBox.builder()
                .boxNumber("BOX-D")
                .grossWeightKg(new BigDecimal("120.000"))
                .volumeCbm(new BigDecimal("0.8000"))
                .build();
        CargoBox withoutVolume = CargoBox.builder()
                .boxNumber("BOX-D0")
                .grossWeightKg(new BigDecimal("120.000"))
                .volumeCbm(BigDecimal.ZERO)
                .build();

        assertThat(calculator.boxDensityKgPerCbm(withVolume)).isEqualByComparingTo("150.00");
        assertThat(calculator.boxDensityKgPerCbm(withoutVolume)).isEqualByComparingTo("0.00");
        // 150 кг/м³ — груз тяжёлый, а 20 кг/м³ — объёмный (его выгоднее везти по тарифу $/м³)
        assertThat(withVolume.isBulkyCargo()).isFalse();
        assertThat(CargoBox.builder().boxNumber("BOX-D3").grossWeightKg(new BigDecimal("16.000"))
                .volumeCbm(new BigDecimal("0.8000")).build().isBulkyCargo()).isTrue();
    }

    @Test
    @DisplayName("Пересчёт USD в локальную валюту с округлением HALF_UP")
    void usdToLocal() {
        assertThat(calculator.usdToLocal(new BigDecimal("95.005"), new BigDecimal("100")))
                .isEqualByComparingTo("9500.50");
    }

    @Test
    @DisplayName("BY_WEIGHT: карго делится между позициями пропорционально чистому весу")
    void splitByNetWeight() {
        BatchItem light = item("A", "0.500", 10);
        BatchItem heavy = item("B", "3.000", 5);
        CargoBox box = box("BOX-1", "20.000", "4.00", "5.00", "10.00");

        Map<Long, BigDecimal> shares = calculator.splitBoxCostLocal(box, new BigDecimal("9500.00"), List.of(light, heavy));

        assertThat(shares.get(light.getId())).isEqualByComparingTo("2375.00");
        assertThat(shares.get(heavy.getId())).isEqualByComparingTo("7125.00");
        assertThat(shares.values()).allSatisfy(v -> assertThat(v).isGreaterThan(BigDecimal.ZERO));
    }

    @Test
    @DisplayName("BY_VOLUME: карго делится пропорционально чистому объёму (объём 1 шт. * кол-во)")
    void splitByNetVolume() {
        CargoBox box = CargoBox.builder().boxNumber("BOX-V").billingType(BillingType.BY_VOLUME).build();
        BatchItem small = itemWithVolume("Плёнка", "0.010000", 4);   // 0.04 м³
        BatchItem large = itemWithVolume("Насос", "0.120000", 1);    // 0.12 м³

        Map<Long, BigDecimal> shares = calculator.splitBoxCostLocal(box, new BigDecimal("1000.00"), List.of(small, large));

        assertThat(calculator.netVolume(small)).isEqualByComparingTo("0.040000");
        assertThat(shares.get(small.getId())).isEqualByComparingTo("250.00");
        assertThat(shares.get(large.getId())).isEqualByComparingTo("750.00");
    }

    @Test
    @DisplayName("BY_VOLUME без объёмов у позиций — fallback на вес, деления на ноль нет")
    void byVolumeFallsBackToWeight() {
        CargoBox box = CargoBox.builder().boxNumber("BOX-V0").billingType(BillingType.BY_VOLUME).build();
        BatchItem light = item("A", "0.500", 10);   // вес есть, объёма нет
        BatchItem heavy = item("B", "1.500", 10);

        Map<Long, BigDecimal> shares = calculator.splitBoxCostLocal(box, new BigDecimal("300.00"), List.of(light, heavy));

        assertThat(shares.get(light.getId())).isEqualByComparingTo("75.00");
        assertThat(shares.get(heavy.getId())).isEqualByComparingTo("225.00");
    }

    @Test
    @DisplayName("Если вес не указан — карго делится по количеству, а не теряется")
    void splitByQuantityWhenWeightIsUnknown() {
        CargoBox box = box("BOX-1", "0.000", "4.00", "5.00", "10.00");
        BatchItem first = item("A", "0.000", 3);
        BatchItem second = item("B", "0.000", 1);

        Map<Long, BigDecimal> shares = calculator.splitBoxCostLocal(box, new BigDecimal("100.00"), List.of(first, second));

        assertThat(shares.get(first.getId())).isEqualByComparingTo("75.00");
        assertThat(shares.get(second.getId())).isEqualByComparingTo("25.00");
    }

    @Test
    @DisplayName("Старая 2-аргументная версия делит по весу (обратная совместимость)")
    void legacyWeightSplitOverload() {
        BatchItem light = item("A", "1.000", 1);
        BatchItem heavy = item("B", "3.000", 1);

        Map<Long, BigDecimal> shares = calculator.splitBoxCostLocal(new BigDecimal("100.00"), List.of(light, heavy));

        assertThat(shares.get(light.getId())).isEqualByComparingTo("25.00");
        assertThat(shares.get(heavy.getId())).isEqualByComparingTo("75.00");
    }

    @Test
    @DisplayName("В пустой коробке делить нечего")
    void splitEmptyBox() {
        CargoBox box = box("BOX-1", "20.000", "4.00", "5.00", "10.00");

        assertThat(calculator.splitBoxCostLocal(box, new BigDecimal("100.00"), List.of())).isEmpty();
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

    private BatchItem itemWithVolume(String name, String volumePerUnit, int quantity) {
        BatchItem item = item(name, "0.000000", quantity);
        item.setUnitVolumeCbm(new BigDecimal(volumePerUnit));
        return item;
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
