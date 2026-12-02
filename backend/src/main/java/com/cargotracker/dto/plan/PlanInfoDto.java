package com.cargotracker.dto.plan;

/**
 * Правила тарифа для интерфейса: лимиты берём с бэкенда, а не дублируем
 * «магическую двойку» в React, а контакт администратора показываем в модалке
 * «что даёт PRO», чтобы пользователь знал, у кого просить доступ.
 */
public record PlanInfoDto(
        int freeBatchLimit,
        String adminContact
) {
}
