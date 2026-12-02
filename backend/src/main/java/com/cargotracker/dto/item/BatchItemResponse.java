package com.cargotracker.dto.item;

import com.cargotracker.entity.BatchItem;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Позиция товара + готовые расчёты себестоимости (Entity наружу не отдаётся).
 *
 * photoUrls — относительные URL фотографий: фронт подставляет к ним origin
 * и показывает через Ant Design Image.PreviewGroup.
 */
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
        int packagesExpected,
        int packagesReceived,
        List<String> photoUrls,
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
                nullToZero(i.getPackagesExpected()), nullToZero(i.getPackagesReceived()),
                i.getPhotoUrls() == null ? List.of() : List.copyOf(i.getPhotoUrls()),
                i.getCreatedAt());
    }

    /** Поля мест появились позже: в старых строках БД они могли остаться NULL. */
    private static int nullToZero(Integer value) {
        return value == null ? 0 : value;
    }
}
