package com.cargotracker.dto.publicapi;

import com.cargotracker.entity.BatchStatus;

import java.time.Instant;
import java.util.List;

/**
 * Ответ публичной страницы трекинга (/track/{token}).
 *
 * Никаких данных пользователя, логинов, курсов валют и закупочных цен:
 * только статус заказа, состав, фотофиксация, вес/объём и взаиморасчёты.
 * Ссылка доступна любому, кто знает токен, поэтому набор полей сознательно узкий.
 */
public record PublicBatchDto(
        String batchName,
        String clientCode,
        BatchStatus status,
        Instant createdAt,
        Instant updatedAt,
        List<PublicItemDto> items,
        List<PublicBoxDto> boxes,
        PublicTotalsDto totals,
        PublicPaymentDto payment
) {
}
