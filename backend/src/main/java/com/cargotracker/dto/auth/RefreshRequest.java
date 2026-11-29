package com.cargotracker.dto.auth;

import jakarta.validation.constraints.NotBlank;

/** Запрос на обновление access-токена по refresh-токену. */
public record RefreshRequest(

        @NotBlank(message = "Refresh-токен обязателен")
        String refreshToken
) {
}
