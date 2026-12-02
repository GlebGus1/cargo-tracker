package com.cargotracker.dto.auth;

import com.cargotracker.entity.Role;
import com.cargotracker.entity.User;
import com.cargotracker.entity.UserPlan;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Наружу никогда не отдаём сущность User целиком — только безопасные поля (пароля тут нет).
 *
 * Поля тарифа нужны бейджу в шапке:
 *  {@code plan}               — сам тариф (FREE у всех новых аккаунтов),
 *  {@code subscriptionEndsAt} — до какой даты действует PRO/PRO_TRIAL (null = FREE или бессрочно),
 *  {@code planDaysLeft}       — сколько дней осталось (считаем на сервере, чтобы часовой пояс
 *                               браузера не показал «-1 день» в последний день подписки),
 *  {@code proActive}          — итог: доступны ли платные функции прямо сейчас
 *                               (ADMIN — всегда true, подпись с истёкшей датой — false).
 */
public record UserDto(
        Long id,
        String username,
        String email,
        Role role,
        UserPlan plan,
        LocalDateTime subscriptionEndsAt,
        Long planDaysLeft,
        boolean proActive,
        boolean blocked,
        Instant createdAt
) {

    public static UserDto from(User user) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        UserPlan plan = user.getPlan() == null ? UserPlan.FREE : user.getPlan();
        boolean proActive = user.isAdmin() || user.isSubscriptionActive(now);
        return new UserDto(user.getId(), user.getUsername(), user.getEmail(), user.getRole(),
                plan, user.getSubscriptionEndsAt(), daysLeft(proActive, user.getSubscriptionEndsAt(), now),
                proActive, user.isBlocked(), user.getCreatedAt());
    }

    /** Дни до конца подписки; null — если платного тарифа нет или он бессрочный (ADMIN). */
    private static Long daysLeft(boolean proActive, LocalDateTime subscriptionEndsAt, LocalDateTime now) {
        if (!proActive || subscriptionEndsAt == null) {
            return null;
        }
        long days = Duration.between(now, subscriptionEndsAt).toDays();
        return Math.max(days, 0L);
    }
}
