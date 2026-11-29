package com.cargotracker.dto.auth;

/** Пара токенов: короткоживущий access + долгий refresh. */
public record TokenPair(String accessToken, String refreshToken, long accessExpiresInSeconds) {
}
