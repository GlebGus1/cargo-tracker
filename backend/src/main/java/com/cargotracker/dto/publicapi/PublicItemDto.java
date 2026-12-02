package com.cargotracker.dto.publicapi;

import java.math.BigDecimal;
import java.util.List;

/**
 * Позиция в публичной ссылке трекинга.
 *
 * ВАЖНО: закупок в юанях, курсов и комиссии байера здесь намеренно нет —
 * страницу открывает клиент по случайному токену, наружу уходит только то,
 * что нужно для приёмки: название, места, вес/объём, фото, трек по Китаю.
 */
public record PublicItemDto(
        String name,
        String sku,
        String boxNumber,
        Integer quantity,
        int packagesExpected,
        int packagesReceived,
        BigDecimal netWeightKg,
        BigDecimal netVolumeCbm,
        String chinaTrackingNo,
        List<String> photoUrls
) {
}
