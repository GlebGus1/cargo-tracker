package com.cargotracker.dto.admin;

import com.cargotracker.entity.UserPlan;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Изменение тарифа пользователя администратором.
 *
 * plan = FREE   — сброс на бесплатный тариф (days игнорируется, срок подписки обнуляется);
 * plan = PRO    — платный тариф;
 * plan = PRO_TRIAL — срочный «тестовый» доступ (та же функциональность, другой смысл в бейдже).
 *
 * extend = true (по умолчанию) — дни ПРИБАВЛЯЮТСЯ к остатку («+30 дней PRO»);
 * extend = false — срок отсчитывается от текущего момента («выдать на 7 дней»).
 */
public record GrantPlanRequest(
        @NotNull(message = "Не указан тариф (FREE, PRO или PRO_TRIAL)")
        UserPlan plan,

        @Min(value = 1, message = "Количество дней должно быть не меньше 1")
        @Max(value = 3650, message = "Количество дней не может быть больше 10 лет")
        Integer days,

        Boolean extend
) {

    public boolean shouldExtend() {
        return extend == null || extend;
    }
}
