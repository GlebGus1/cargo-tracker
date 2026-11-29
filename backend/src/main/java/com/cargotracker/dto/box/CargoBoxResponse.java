package com.cargotracker.dto.box;

import com.cargotracker.entity.CargoBox;

import java.math.BigDecimal;

/** Карго-коробка + рассчитанная стоимость доставки. */
public record CargoBoxResponse(
        Long id,
        Long batchId,
        String boxNumber,
        BigDecimal grossWeightKg,
        BigDecimal netWeightKg,
        BigDecimal tariffPerKgUsd,
        BigDecimal packingUsd,
        BigDecimal insuranceUsd,
        BigDecimal lengthCm,
        BigDecimal widthCm,
        BigDecimal heightCm,
        BigDecimal cargoCostUsd,
        BigDecimal cargoCostLocal,
        long itemsCount
) {

    public static CargoBoxResponse of(CargoBox b, long itemsCount) {
        return new CargoBoxResponse(
                b.getId(), b.getBatch().getId(), b.getBoxNumber(), b.getGrossWeightKg(),
                b.getNetWeightKg(), b.getTariffPerKgUsd(), b.getPackingUsd(), b.getInsuranceUsd(),
                b.getLengthCm(), b.getWidthCm(), b.getHeightCm(),
                b.getCargoCostUsd(), b.getCargoCostLocal(), itemsCount);
    }
}
