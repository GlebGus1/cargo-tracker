package com.cargotracker.dto.publicapi;

import java.math.BigDecimal;

/** Коробка в публичной ссылке: только габариты и вес, без тарифов и упаковки. */
public record PublicBoxDto(
        String boxNumber,
        BigDecimal grossWeightKg,
        BigDecimal netWeightKg,
        BigDecimal volumeCbm,
        /** Габариты одной строкой («60×50×40 см») — клиенту важно для приёмки. */
        String dimensions,
        int itemsCount
) {
}
