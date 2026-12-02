package com.cargotracker.dto.admin;

import com.cargotracker.dto.auth.UserDto;

/**
 * Строка таблицы админ-панели: обычный UserDto (роль, тариф, срок подписки, блокировка)
 * плюс количество партий — оно показывает, упёрся ли пользователь в лимит FREE.
 *
 * Сущность наружу не отдаём: составная DTO собирается из уже безопасного UserDto.
 */
public record AdminUserDto(
        UserDto user,
        long batchesCount
) {
}
