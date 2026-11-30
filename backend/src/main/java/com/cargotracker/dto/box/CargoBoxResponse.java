package com.cargotracker.dto.box;

import com.cargotracker.entity.BillingType;
import com.cargotracker.entity.CargoBox;

import java.math.BigDecimal;

/**
 * Карго-коробка + рассчитанная стоимость доставки, объём и плотность.
 * Поле {@code tariffUsd} — универсальное имя тарифа, {@code tariffPerKgUsd} — старое.
 */
public record CargoBoxResponse(
        Long id,
        Long batchId,
        String boxNumber,
        BigDecimal grossWeightKg,
        BigDecimal netWeightKg,
        BigDecimal tariffUsd,
        BigDecimal tariffPerKgUsd,
        BillingType billingType,
        BigDecimal packingUsd,
        BigDecimal insuranceUsd,
        BigDecimal lengthCm,
        BigDecimal widthCm,
        BigDecimal heightCm,
        BigDecimal volumeCbm,
        BigDecimal densityKgPerCbm,
        boolean bulkyCargo,
        BigDecimal cargoCostUsd,
        BigDecimal cargoCostLocal,
        long itemsCount
) {

    public static CargoBoxResponse of(CargoBox b, long itemsCount) {
        return new CargoBoxResponse(
                b.getId(), b.getBatch().getId(), b.getBoxNumber(), b.getGrossWeightKg(),
                b.getNetWeightKg(), b.getTariffPerKgUsd(), b.getTariffPerKgUsd(),
                b.billingTypeOrDefault(), b.getPackingUsd(), b.getInsuranceUsd(),
                b.getLengthCm(), b.getWidthCm(), b.getHeightCm(),
                b.getVolumeCbm(), b.getDensityKgPerCbm(), b.isBulkyCargo(),
                b.getCargoCostUsd(), b.getCargoCostLocal(), itemsCount);
    }
}
