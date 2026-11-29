package com.cargotracker.dto.auth;

/**
 * Ответ авторизации: пара токенов + профиль пользователя.
 * expiresIn — время жизни access-токена в секундах.
 */
public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        UserDto user
) {
}
