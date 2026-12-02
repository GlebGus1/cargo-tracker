package com.cargotracker.dto.error;

import java.time.Instant;
import java.util.Map;

/**
 * Единый формат ошибки для всех эндпоинтов.
 *
 * {@code code} — машинный код ошибки (например {@code PRO_REQUIRED} или
 * {@code ACCOUNT_BLOCKED}): фронтенд ветвится по нему, а не по тексту сообщения,
 * которое переводится и может измениться. Пустой код не попадает в JSON
 * (spring.jackson.default-property-inclusion=non_null).
 */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        /** Машинный код ошибки или null, если он не нужен. */
        String code,
        String path,
        /** Поля с ошибками валидации: имя поля -> сообщение. */
        Map<String, String> fieldErrors
) {
}
