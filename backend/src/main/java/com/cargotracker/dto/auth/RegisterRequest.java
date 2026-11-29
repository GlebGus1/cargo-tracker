package com.cargotracker.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Запрос регистрации. Пароль проверяется по длине, а не по «сложности»,
 * чтобы не мешать демо-режиму, но минимум остаётся разумным.
 */
public record RegisterRequest(

        @NotBlank(message = "Логин обязателен")
        @Size(min = 3, max = 60, message = "Логин от 3 до 60 символов")
        String username,

        @NotBlank(message = "Email обязателен")
        @Email(message = "Некорректный email")
        @Size(max = 120)
        String email,

        @NotBlank(message = "Пароль обязателен")
        @Size(min = 6, max = 68, message = "Пароль от 6 до 68 символов")
        String password
) {
}
