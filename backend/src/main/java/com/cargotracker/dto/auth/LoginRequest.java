package com.cargotracker.dto.auth;

import jakarta.validation.constraints.NotBlank;

/** Логин по username или email. */
public record LoginRequest(

        @NotBlank(message = "Укажите логин или email")
        String usernameOrEmail,

        @NotBlank(message = "Укажите пароль")
        String password
) {
}
