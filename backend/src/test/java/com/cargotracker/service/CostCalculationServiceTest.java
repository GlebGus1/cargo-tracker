package com.cargotracker.service;

import com.cargotracker.dto.batch.CostSummaryDto;
import com.cargotracker.entity.BatchItem;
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

    private BatchItem findById(List<BatchItem> items, Long id) {
        return items.stream().filter(i -> i.getId().equals(id)).findFirst().orElseThrow();
    }
}
