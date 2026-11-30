package com.cargotracker.service;

import com.cargotracker.dto.box.CargoBoxRequest;
import com.cargotracker.dto.box.CargoBoxResponse;
import com.cargotracker.entity.BatchItem;
import com.cargotracker.entity.CargoBox;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.exception.BusinessRuleException;
import com.cargotracker.exception.NotFoundException;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.repository.CargoBoxRepository;
import com.cargotracker.service.support.BatchAccessGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/**
 * Карго-коробки партии. При изменении веса брутто, объёма, тарифа, типа
 * тарификации, упаковки или страховки пересчитывается вся партия: меняется
 * база распределения (чистый вес позиций либо их чистый объём).
 */
@Service
@RequiredArgsConstructor
public class CargoBoxService {

    private final CargoBoxRepository cargoBoxRepository;
    private final BatchItemRepository batchItemRepository;
    private final BatchAccessGuard accessGuard;
    private final CostCalculationService costCalculationService;

    @Transactional
    public List<CargoBoxResponse> list(Long userId, Long batchId) {
        accessGuard.requireBatch(batchId, userId);
        costCalculationService.recalculateBatch(batchId);
        return cargoBoxRepository.findByBatchIdOrderByIdAsc(batchId).stream()
                .map(box -> CargoBoxResponse.of(box, countInBox(batchId, box.getId())))
                .toList();
    }

    @Transactional
    public CargoBoxResponse create(Long userId, Long batchId, CargoBoxRequest request) {
        PurchaseBatch batch = accessGuard.requireBatch(batchId, userId);
        accessGuard.assertEditable(batch);
        requireFreeNumber(batchId, request.boxNumber(), null);

        CargoBox box = CargoBox.builder().batch(batch).build();
        applyRequest(box, request);
        CargoBox saved = cargoBoxRepository.save(box);
        costCalculationService.recalculateBatch(batchId);
        return CargoBoxResponse.of(saved, 0);
    }

    @Transactional
    public CargoBoxResponse update(Long userId, Long boxId, CargoBoxRequest request) {
        CargoBox box = requireBox(boxId, userId);
        accessGuard.assertEditable(box.getBatch());
        requireFreeNumber(box.getBatch().getId(), request.boxNumber(), boxId);

        applyRequest(box, request);
        cargoBoxRepository.save(box);
        costCalculationService.recalculateBatch(box.getBatch().getId());
        return CargoBoxResponse.of(box, countInBox(box.getBatch().getId(), boxId));
    }

    /** При удалении коробки позиции остаются, но остаются без карго-составляющей. */
    @Transactional
    public void delete(Long userId, Long boxId) {
        CargoBox box = requireBox(boxId, userId);
        Long batchId = box.getBatch().getId();

        List<BatchItem> items = batchItemRepository.findAllByBatchId(batchId);
        items.stream().filter(item -> item.getBox() != null && item.getBox().getId().equals(boxId))
                .forEach(item -> item.setBox(null));
        batchItemRepository.saveAll(items);

        cargoBoxRepository.delete(box);
        costCalculationService.recalculateBatch(batchId);
    }

    private CargoBox requireBox(Long boxId, Long userId) {
        return cargoBoxRepository.findByIdAndUserId(boxId, userId)
                .orElseThrow(() -> new NotFoundException("Коробка " + boxId + " не найдена"));
    }

    private void requireFreeNumber(Long batchId, String boxNumber, Long allowedBoxId) {
        cargoBoxRepository.findByBatchIdOrderByIdAsc(batchId).stream()
                .filter(existing -> existing.getBoxNumber().equalsIgnoreCase(boxNumber.trim()))
                .filter(existing -> allowedBoxId == null || !existing.getId().equals(allowedBoxId))
                .findAny()
                .ifPresent(existing -> {
                    throw new BusinessRuleException("Номер коробки «" + boxNumber + "» уже используется в партии");
                });
    }

    private long countInBox(Long batchId, Long boxId) {
        return batchItemRepository.findAllByBatchId(batchId).stream()
                .filter(item -> item.getBox() != null && item.getBox().getId().equals(boxId))
                .count();
    }

    private void applyRequest(CargoBox box, CargoBoxRequest request) {
        box.setBoxNumber(request.boxNumber().trim());
        box.setGrossWeightKg(request.grossWeightKg());
        box.setTariffPerKgUsd(request.tariff());
        box.setBillingType(request.billingTypeOrDefault());
        box.setPackingUsd(request.packingUsd());
        box.setInsuranceUsd(request.insuranceUsd());
        box.setLengthCm(request.lengthCm());
        box.setWidthCm(request.widthCm());
        box.setHeightCm(request.heightCm());
        // Ручной объём используем только если габаритов нет — иначе правит математика.
        if (!box.hasAllDimensions() && request.volumeCbm() != null) {
            box.setVolumeCbm(request.volumeCbm().setScale(CargoBox.VOLUME_SCALE, java.math.RoundingMode.HALF_UP));
        }
        box.applyVolumeFromDimensions();
    }
}
