package com.cargotracker.dto.publicapi;

import java.math.BigDecimal;

/** Свод по заказу для публичной страницы: позиции, коробки, вес, объём, места. */
public record PublicTotalsDto(
        int itemsCount,
        int boxesCount,
        BigDecimal netWeightKg,
        BigDecimal grossWeightKg,
        BigDecimal netVolumeCbm,
        BigDecimal boxVolumeCbm,
        int packagesExpected,
        int packagesReceived
) {
}
