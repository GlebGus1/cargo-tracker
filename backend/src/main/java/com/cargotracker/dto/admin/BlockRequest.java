package com.cargotracker.dto.admin;

import jakarta.validation.constraints.NotNull;

/** Блокировка и разблокировка учётки (кнопка «Блок / Разблок» в админ-панели). */
public record BlockRequest(
        @NotNull(message = "Не указано состояние блокировки (true или false)")
        Boolean blocked
) {
}
