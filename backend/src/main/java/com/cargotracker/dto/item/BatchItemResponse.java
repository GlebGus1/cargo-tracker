package com.cargotracker.dto.item;

import com.cargotracker.entity.BatchItem;

import java.math.BigDecimal;
import java.time.Instant;

/** Позиция товара + готовые расчёты себестоимости (Entity наружу не отдаётся). */
public record BatchItemResponse(
        Long id,
        Long batchId,
        Long boxId,
        String boxNumber,
        String name,
        String sku,
        BigDecimal unitPriceCny,
        Integer quantity,
        BigDecimal chinaShippingCny,
        BigDecimal weightKgPerUnit,
        BigDecimal netWeightKg,
        BigDecimal unitVolumeCbm,
        BigDecimal netVolumeCbm,
        String chinaTrackingNo,
        String comment,
        BigDecimal costPerUnitLocal,
        BigDecimal cargoCostPerUnitLocal,
        BigDecimal totalCostLocal,
        Instant createdAt
) {

    public static BatchItemResponse from(BatchItem i) {
        BigDecimal net = i.getWeightKgPerUnit().multiply(BigDecimal.valueOf(i.getQuantity()))
                .setScale(3, java.math.RoundingMode.HALF_UP);
        BigDecimal unitVolume = i.getUnitVolumeCbm() == null
                ? BigDecimal.ZERO.setScale(6, java.math.RoundingMode.HALF_UP) : i.getUnitVolumeCbm();
        BigDecimal netVolume = unitVolume.multiply(BigDecimal.valueOf(i.getQuantity()))
                .setScale(6, java.math.RoundingMode.HALF_UP);
        return new BatchItemResponse(
                i.getId(), i.getBatch().getId(),
                i.getBox() == null ? null : i.getBox().getId(),
                i.getBox() == null ? null : i.getBox().getBoxNumber(),
                i.getName(), i.getSku(), i.getUnitPriceCny(), i.getQuantity(),
                i.getChinaShippingCny(), i.getWeightKgPerUnit(), net,
                unitVolume, netVolume,
                i.getChinaTrackingNo(), i.getComment(),
                i.getCostPerUnitLocal(), i.getCargoCostPerUnitLocal(), i.getTotalCostLocal(),
                i.getCreatedAt());
    }
}
