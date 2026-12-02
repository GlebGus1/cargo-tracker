package com.cargotracker.repository.projection;

import java.math.BigDecimal;

/** Агрегат по партиям пользователя (аналитика): количество и сумма предоплат. */
public interface UserBatchTotals {

    long getBatchesCount();

    /** Сумма предоплат клиентов; sum() возвращает null, если партий нет. */
    BigDecimal getPrepayment();
}
