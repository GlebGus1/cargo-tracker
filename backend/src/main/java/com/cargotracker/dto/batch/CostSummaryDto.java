package com.cargotracker.dto.batch;

import java.math.BigDecimal;

/**
 * Итоги партии, собранные из расчётных полей товаров и коробок.
 * Все суммы — в локальной валюте партии.
 */
public record CostSummaryDto(
        long itemsCount,
        long boxesCount,
        BigDecimal goodsCost,
        BigDecimal chinaShippingCost,
        BigDecimal buyerCommissionCost,
        BigDecimal cargoCost,
        BigDecimal totalCost,
        BigDecimal netWeightKg,
        BigDecimal grossWeightKg,
        /** Чистый объём всех позиций (unitVolumeCbm * quantity), м³. */
        BigDecimal netVolumeCbm,
        /** Суммарный объём карго-коробок партии, м³. */
        BigDecimal boxVolumeCbm
) {
}
