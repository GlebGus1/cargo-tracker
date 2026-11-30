package com.cargotracker.service;

import com.cargotracker.dto.batch.CostSummaryDto;
import com.cargotracker.entity.BatchItem;
import com.cargotracker.entity.CargoBox;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.repository.CargoBoxRepository;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.repository.projection.BatchBoxTotals;
import com.cargotracker.repository.projection.BatchItemTotals;
import com.cargotracker.service.cost.CostCalculator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Оркестратор пересчёта: загружает данные партии, вызывает чистый
 * {@link CostCalculator} и сохраняет результаты в БД.
 *
 * Вызывается автоматически после любой модификации партии / товара / коробки,
 * поэтому в БД всегда лежат актуальные себестоимости.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CostCalculationService {

    private final PurchaseBatchRepository purchaseBatchRepository;
    private final BatchItemRepository batchItemRepository;
    private final CargoBoxRepository cargoBoxRepository;
    private final CostCalculator calculator;

    /**
     * Быстрая сводка по уже сохранённым расчётным полям (один запрос к товарам
     * и один к коробкам) — используется при выдаче списка партий.
     */
    @Transactional(readOnly = true)
    public CostSummaryDto summaryOf(Long batchId) {
        BatchItemTotals items = batchItemRepository.readTotals(batchId);
        BatchBoxTotals boxes = cargoBoxRepository.readTotals(batchId);

        BigDecimal goods = CostCalculator.zeroIfNull(items.getGoods());
        BigDecimal shipping = CostCalculator.zeroIfNull(items.getChinaShipping());
        BigDecimal commission = CostCalculator.zeroIfNull(items.getCommission());
        BigDecimal cargo = CostCalculator.zeroIfNull(items.getCargo());
        BigDecimal total = goods.add(shipping).add(commission).add(cargo);

        return new CostSummaryDto(items.getItemsCount(), boxes.getBoxesCount(),
                goods, shipping, commission, cargo, total,
                CostCalculator.zeroIfNull(items.getNetWeight()),
                CostCalculator.zeroIfNull(boxes.getGrossWeight()),
                CostCalculator.zeroIfNull(items.getNetVolume()),
                CostCalculator.zeroIfNull(boxes.getVolume()));
    }

    /**
     * Полный пересчёт партии: стоимости коробок, доли карго на каждую позицию,
     * себестоимости позиции и итоговой сводки.
     */
    @Transactional
    public CostSummaryDto recalculateBatch(Long batchId) {
        PurchaseBatch batch = purchaseBatchRepository.findById(batchId).orElse(null);
        if (batch == null) {
            log.debug("Партия {} уже удалена — пересчёт не требуется", batchId);
            return emptySummary();
        }

        List<BatchItem> items = batchItemRepository.findAllByBatchId(batchId);
        List<CargoBox> boxes = cargoBoxRepository.findByBatchIdOrderByIdAsc(batchId);
        Map<Long, BigDecimal> cargoShareByItemId = priceBoxes(batch, boxes, items);

        BigDecimal goods = BigDecimal.ZERO;
        BigDecimal shipping = BigDecimal.ZERO;
        BigDecimal commission = BigDecimal.ZERO;
        BigDecimal cargo = BigDecimal.ZERO;
        BigDecimal netWeight = BigDecimal.ZERO;
        BigDecimal netVolume = BigDecimal.ZERO;

        for (BatchItem item : items) {
            BigDecimal share = cargoShareByItemId.getOrDefault(item.getId(), CostCalculator.ZERO_MONEY);
            CostCalculator.ItemCosting costing = calculator.costItem(item, batch, share);

            item.setGoodsCostLocal(costing.goodsCost());
            item.setChinaShippingCostLocal(costing.chinaShippingCost());
            item.setBuyerCommissionCostLocal(costing.buyerCommissionCost());
            item.setCargoCostPerUnitLocal(costing.cargoCostPerUnit());
            item.setCostPerUnitLocal(costing.costPerUnit());
            item.setTotalCostLocal(costing.totalCost());

            goods = goods.add(costing.goodsCost());
            shipping = shipping.add(costing.chinaShippingCost());
            commission = commission.add(costing.buyerCommissionCost());
            cargo = cargo.add(costing.cargoCost());
            netWeight = netWeight.add(calculator.netWeight(item));
            netVolume = netVolume.add(calculator.netVolume(item));
        }
        batchItemRepository.saveAll(items);

        BigDecimal grossWeight = boxes.stream().map(CargoBox::getGrossWeightKg)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal boxVolume = boxes.stream().map(CargoBox::getVolumeCbm)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);

        return new CostSummaryDto(items.size(), boxes.size(),
                calculator.zeroIfNull(goods), calculator.zeroIfNull(shipping),
                calculator.zeroIfNull(commission), calculator.zeroIfNull(cargo),
                goods.add(shipping).add(commission).add(cargo),
                netWeight, grossWeight, netVolume, boxVolume);
    }

    /**
     * Считает стоимость каждой коробки и раскладывает её по позициям.
     * Позиции без коробки остаются без карго-составляющей.
     */
    private Map<Long, BigDecimal> priceBoxes(PurchaseBatch batch, List<CargoBox> boxes, List<BatchItem> items) {
        Map<Long, BigDecimal> shareByItemId = new HashMap<>();
        List<CargoBox> changed = new ArrayList<>();

        for (CargoBox box : boxes) {
            // Старые строки БД могли быть записаны без объёма: пересчитываем из габаритов,
            // иначе тариф BY_VOLUME даст ноль.
            box.applyVolumeFromDimensions();

            List<BatchItem> boxItems = items.stream()
                    .filter(item -> Objects.equals(boxId(item), box.getId()))
                    .toList();

            BigDecimal costUsd = calculator.boxCargoCostUsd(box);
            BigDecimal costLocal = calculator.usdToLocal(costUsd, batch.getRateUsdToLocal());
            BigDecimal boxNetWeight = boxItems.stream().map(calculator::netWeight)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            box.setCargoCostUsd(costUsd);
            box.setCargoCostLocal(costLocal);
            box.setNetWeightKg(boxNetWeight);
            changed.add(box);

            shareByItemId.putAll(calculator.splitBoxCostLocal(box, costLocal, boxItems));
        }
        cargoBoxRepository.saveAll(changed);
        return shareByItemId;
    }

    private Long boxId(BatchItem item) {
        CargoBox box = item.getBox();
        return box == null ? null : box.getId();
    }

    private CostSummaryDto emptySummary() {
        return new CostSummaryDto(0, 0, CostCalculator.ZERO_MONEY, CostCalculator.ZERO_MONEY,
                CostCalculator.ZERO_MONEY, CostCalculator.ZERO_MONEY, CostCalculator.ZERO_MONEY,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }
}
