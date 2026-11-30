package com.cargotracker.service;

import com.cargotracker.dto.batch.CostSummaryDto;
import com.cargotracker.entity.BatchItem;
import com.cargotracker.entity.BillingType;
import com.cargotracker.entity.CargoBox;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.repository.CargoBoxRepository;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.service.cost.CostCalculator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Тест сервисной части пересчёта: репозитории — моки, математика — настоящая.
 * Проверяем, КАКИЕ значения сервис кладёт в сущности и сводку.
 */
@ExtendWith(MockitoExtension.class)
class CostCalculationServiceTest {

    @Mock
    private PurchaseBatchRepository purchaseBatchRepository;
    @Mock
    private BatchItemRepository batchItemRepository;
    @Mock
    private CargoBoxRepository cargoBoxRepository;

    private CostCalculationService service;

    private PurchaseBatch batch;
    private CargoBox box;
    private BatchItem light;
    private BatchItem heavy;

    @BeforeEach
    void setUp() {
        service = new CostCalculationService(purchaseBatchRepository, batchItemRepository,
                cargoBoxRepository, new CostCalculator());

        batch = PurchaseBatch.builder()
                .id(1L)
                .name("Партия №1")
                .rateCnyToLocal(new BigDecimal("12.000000"))
                .rateUsdToLocal(new BigDecimal("100.000000"))
                .commissionPercent(new BigDecimal("5.0000"))
                .build();

        box = CargoBox.builder()
                .id(10L)
                .boxNumber("CARGO-001")
                .grossWeightKg(new BigDecimal("20.000"))
                .tariffPerKgUsd(new BigDecimal("4.00"))
                .packingUsd(new BigDecimal("5.00"))
                .insuranceUsd(new BigDecimal("10.00"))
                .build();

        light = BatchItem.builder()
                .id(100L).name("Чехол").quantity(10)
                .unitPriceCny(new BigDecimal("30.0000"))
                .chinaShippingCny(new BigDecimal("100.0000"))
                .weightKgPerUnit(new BigDecimal("0.500000"))
                .build();
        light.setBox(box);

        heavy = BatchItem.builder()
                .id(200L).name("Рюкзак").quantity(5)
                .unitPriceCny(new BigDecimal("120.0000"))
                .chinaShippingCny(new BigDecimal("0.0000"))
                .weightKgPerUnit(new BigDecimal("3.000000"))
                .build();
        heavy.setBox(box);
    }

    @Test
    @DisplayName("Коробка 95$ -> 9500 мест. и её стоимость делится по чистому весу")
    void recalculatesItemsAndBoxes() {
        when(purchaseBatchRepository.findById(1L)).thenReturn(Optional.of(batch));
        when(batchItemRepository.findAllByBatchId(1L)).thenReturn(List.of(light, heavy));
        when(cargoBoxRepository.findByBatchIdOrderByIdAsc(1L)).thenReturn(List.of(box));

        CostSummaryDto summary = service.recalculateBatch(1L);

        // Коробка: 20 кг * 4$ + 5$ + 10$ = 95$; 95$ * 100 = 9500 местных
        assertThat(box.getCargoCostUsd()).isEqualByComparingTo("95.00");
        assertThat(box.getCargoCostLocal()).isEqualByComparingTo("9500.00");
        assertThat(box.getNetWeightKg()).isEqualByComparingTo("20.000");

        ArgumentCaptor<List<BatchItem>> saved = ArgumentCaptor.forClass(List.class);
        verify(batchItemRepository).saveAll(saved.capture());

        BatchItem savedLight = findById(saved.getValue(), 100L);
        // чистый вес 5 кг из 20 -> доля 2375.00, на штуку 237.50
        assertThat(savedLight.getCargoCostPerUnitLocal()).isEqualByComparingTo("237.50");
        assertThat(savedLight.getGoodsCostLocal()).isEqualByComparingTo("3600.00");
        assertThat(savedLight.getChinaShippingCostLocal()).isEqualByComparingTo("1200.00");
        assertThat(savedLight.getBuyerCommissionCostLocal()).isEqualByComparingTo("240.00");
        assertThat(savedLight.getTotalCostLocal()).isEqualByComparingTo("7415.00");
        assertThat(savedLight.getCostPerUnitLocal()).isEqualByComparingTo("741.50");

        BatchItem savedHeavy = findById(saved.getValue(), 200L);
        assertThat(savedHeavy.getCargoCostPerUnitLocal()).isEqualByComparingTo("1425.00");
        assertThat(savedHeavy.getGoodsCostLocal()).isEqualByComparingTo("7200.00");
        assertThat(savedHeavy.getTotalCostLocal()).isEqualByComparingTo("14685.00");
        assertThat(savedHeavy.getCostPerUnitLocal()).isEqualByComparingTo("2937.00");

        assertThat(summary.itemsCount()).isEqualTo(2);
        assertThat(summary.boxesCount()).isEqualTo(1);
        assertThat(summary.goodsCost()).isEqualByComparingTo("10800.00");
        assertThat(summary.cargoCost()).isEqualByComparingTo("9500.00");
        assertThat(summary.totalCost()).isEqualByComparingTo("22100.00");
        assertThat(summary.netWeightKg()).isEqualByComparingTo("20.000");
        assertThat(summary.grossWeightKg()).isEqualByComparingTo("20.000");
    }

    @Test
    @DisplayName("Товар без коробки не получает карго-составляющую")
    void itemWithoutBoxHasNoCargoCost() {
        light.setBox(null);
        when(purchaseBatchRepository.findById(1L)).thenReturn(Optional.of(batch));
        when(batchItemRepository.findAllByBatchId(1L)).thenReturn(List.of(light));
        when(cargoBoxRepository.findByBatchIdOrderByIdAsc(1L)).thenReturn(List.of());

        service.recalculateBatch(1L);

        assertThat(light.getCargoCostPerUnitLocal()).isEqualByComparingTo("0.00");
        assertThat(light.getCostPerUnitLocal()).isEqualByComparingTo("504.00");
    }

    @Test
    @DisplayName("Изменение тарифа коробки меняет себестоимость всех товаров в ней")
    void tariffChangeShiftsItemCost() {
        when(purchaseBatchRepository.findById(1L)).thenReturn(Optional.of(batch));
        when(batchItemRepository.findAllByBatchId(1L)).thenReturn(List.of(heavy));
        when(cargoBoxRepository.findByBatchIdOrderByIdAsc(1L)).thenReturn(List.of(box));

        BigDecimal before = service.recalculateBatch(1L).cargoCost();
        box.setTariffPerKgUsd(new BigDecimal("8.00"));
        CostSummaryDto after = service.recalculateBatch(1L);

        assertThat(before).isEqualByComparingTo("9500.00");
        assertThat(after.cargoCost()).isEqualByComparingTo("17500.00");
        assertThat(heavy.getCargoCostPerUnitLocal()).isEqualByComparingTo("3500.00");
    }

    @Test
    @DisplayName("Удалённую партию не пересчитываем и ничего не сохраняем")
    void skipsMissingBatch() {
        when(purchaseBatchRepository.findById(anyLong())).thenReturn(Optional.empty());

        CostSummaryDto summary = service.recalculateBatch(99L);

        assertThat(summary.itemsCount()).isZero();
        assertThat(summary.totalCost()).isEqualByComparingTo("0.00");
        verify(batchItemRepository, never()).saveAll(any());
        verify(cargoBoxRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("BY_VOLUME: коробка 0.8 м³ * 120$ даёт 111$, доля делится по чистому объёму позиций")
    void recalculateByVolumeSplitsByVolume() {
        CargoBox volumeBox = CargoBox.builder()
                .id(10L).boxNumber("CARGO-V1")
                .billingType(BillingType.BY_VOLUME)
                .grossWeightKg(new BigDecimal("20.000"))
                .volumeCbm(new BigDecimal("0.8000"))
                .tariffPerKgUsd(new BigDecimal("120.0000"))   // $ за м³
                .packingUsd(new BigDecimal("5.00"))
                .insuranceUsd(new BigDecimal("10.00"))
                .build();
        BatchItem voluminous = withVolume(light, "0.020000");   // 10 шт * 0.02 = 0.2 м³
        BatchItem bulky = withVolume(heavy, "0.120000");        // 5 шт * 0.12 = 0.6 м³
        voluminous.setBox(volumeBox);
        bulky.setBox(volumeBox);

        when(purchaseBatchRepository.findById(1L)).thenReturn(Optional.of(batch));
        when(batchItemRepository.findAllByBatchId(1L)).thenReturn(List.of(voluminous, bulky));
        when(cargoBoxRepository.findByBatchIdOrderByIdAsc(1L)).thenReturn(List.of(volumeBox));

        CostSummaryDto summary = service.recalculateBatch(1L);

        // 0.8 м³ * 120$ + 5$ + 10$ = 111$ -> 11100 местных
        assertThat(volumeBox.getCargoCostUsd()).isEqualByComparingTo("111.00");
        assertThat(volumeBox.getCargoCostLocal()).isEqualByComparingTo("11100.00");
        assertThat(volumeBox.getDensityKgPerCbm()).isEqualByComparingTo("25.00");
        assertThat(volumeBox.isBulkyCargo()).isTrue();   // 25 кг/м³ — груз объёмный

        assertThat(voluminous.getCargoCostPerUnitLocal()).isEqualByComparingTo("277.50");  // 2775 / 10
        assertThat(bulky.getCargoCostPerUnitLocal()).isEqualByComparingTo("1665.00");      // 8325 / 5

        assertThat(summary.netVolumeCbm()).isEqualByComparingTo("0.800000");
        assertThat(summary.boxVolumeCbm()).isEqualByComparingTo("0.8000");
        assertThat(summary.cargoCost()).isEqualByComparingTo("11100.00");
    }

    @Test
    @DisplayName("BY_VOLUME без объёмов у позиций: fallback на вес, деления на ноль нет")
    void byVolumeFallsBackToWeight() {
        CargoBox volumeBox = CargoBox.builder()
                .id(10L).boxNumber("CARGO-V2")
                .billingType(BillingType.BY_VOLUME)
                .grossWeightKg(new BigDecimal("20.000"))
                .volumeCbm(new BigDecimal("0.5000"))
                .tariffPerKgUsd(new BigDecimal("100.0000"))
                .packingUsd(BigDecimal.ZERO)
                .insuranceUsd(BigDecimal.ZERO)
                .build();
        light.setBox(volumeBox);
        heavy.setBox(volumeBox);

        when(purchaseBatchRepository.findById(1L)).thenReturn(Optional.of(batch));
        when(batchItemRepository.findAllByBatchId(1L)).thenReturn(List.of(light, heavy));
        when(cargoBoxRepository.findByBatchIdOrderByIdAsc(1L)).thenReturn(List.of(volumeBox));

        service.recalculateBatch(1L);

        // база по объёму = 0 -> делим по чистому весу: 5 кг и 15 кг из 20
        assertThat(light.getCargoCostPerUnitLocal()).isEqualByComparingTo("125.00");
        assertThat(heavy.getCargoCostPerUnitLocal()).isEqualByComparingTo("750.00");
        assertThat(volumeBox.getCargoCostUsd()).isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName("Ни веса, ни объёма: стоимость коробки делится поровну по количеству")
    void withoutWeightAndVolumeSplitsByQuantity() {
        CargoBox volumeBox = CargoBox.builder()
                .id(10L).boxNumber("CARGO-V3")
                .billingType(BillingType.BY_VOLUME)
                .volumeCbm(new BigDecimal("0.5000"))
                .tariffPerKgUsd(new BigDecimal("100.0000"))
                .packingUsd(BigDecimal.ZERO)
                .insuranceUsd(BigDecimal.ZERO)
                .build();
        BatchItem first = BatchItem.builder().id(300L).name("Первый").quantity(3)
                .unitPriceCny(new BigDecimal("10.0000")).chinaShippingCny(BigDecimal.ZERO)
                .weightKgPerUnit(BigDecimal.ZERO).build();
        BatchItem second = BatchItem.builder().id(301L).name("Второй").quantity(1)
                .unitPriceCny(new BigDecimal("10.0000")).chinaShippingCny(BigDecimal.ZERO)
                .weightKgPerUnit(BigDecimal.ZERO).build();
        first.setBox(volumeBox);
        second.setBox(volumeBox);

        when(purchaseBatchRepository.findById(1L)).thenReturn(Optional.of(batch));
        when(batchItemRepository.findAllByBatchId(1L)).thenReturn(List.of(first, second));
        when(cargoBoxRepository.findByBatchIdOrderByIdAsc(1L)).thenReturn(List.of(volumeBox));

        service.recalculateBatch(1L);

        // 50$ * 100 = 5000 местных: 3/4 и 1/4, а на штуку — одинаково (3 шт и 1 шт)
        assertThat(first.getCargoCostPerUnitLocal()).isEqualByComparingTo("1250.00");
        assertThat(second.getCargoCostPerUnitLocal()).isEqualByComparingTo("1250.00");
    }

    @Test
    @DisplayName("Габариты 60×40×33 см превращаются в объём 0.0792 м³ и плотность")
    void dimensionsBecomeVolumeAndDensity() {
        CargoBox measured = CargoBox.builder()
                .id(11L).boxNumber("CARGO-M1")
                .grossWeightKg(new BigDecimal("19.800"))
                .lengthCm(new BigDecimal("60"))
                .widthCm(new BigDecimal("40"))
                .heightCm(new BigDecimal("33"))
                .tariffPerKgUsd(new BigDecimal("4.0000"))
                .packingUsd(BigDecimal.ZERO)
                .insuranceUsd(BigDecimal.ZERO)
                .build();
        measured.applyVolumeFromDimensions();

        assertThat(measured.getVolumeCbm()).isEqualByComparingTo("0.0792");
        assertThat(measured.getDensityKgPerCbm()).isEqualByComparingTo("250.00");
        assertThat(measured.isBulkyCargo()).isFalse();
    }

    @Test
    @DisplayName("Без габаритов объём можно ввести вручную — математика его не затирает")
    void manualVolumeIsKeptWithoutDimensions() {
        CargoBox manual = CargoBox.builder()
                .id(12L).boxNumber("CARGO-M2")
                .lengthCm(new BigDecimal("60"))   // одного габарита недостаточно
                .widthCm(new BigDecimal("40"))
                .volumeCbm(new BigDecimal("0.3500"))
                .build();
        manual.applyVolumeFromDimensions();

        assertThat(manual.hasAllDimensions()).isFalse();
        assertThat(manual.getVolumeCbm()).isEqualByComparingTo("0.3500");
    }

    private BatchItem withVolume(BatchItem item, String unitVolume) {
        item.setUnitVolumeCbm(new BigDecimal(unitVolume));
        return item;
    }

    private BatchItem findById(List<BatchItem> items, Long id) {
        return items.stream().filter(i -> i.getId().equals(id)).findFirst().orElseThrow();
    }
}
