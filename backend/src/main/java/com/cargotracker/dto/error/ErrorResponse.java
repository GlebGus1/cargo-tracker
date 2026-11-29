package com.cargotracker.dto.error;

import java.time.Instant;
import java.util.Map;

/** Единый формат ошибки для всех эндпоинтов. */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        /** Поля с ошибками валидации: имя поля -> сообщение. */
        Map<String, String> fieldErrors
) {
}
