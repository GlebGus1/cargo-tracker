package com.cargotracker.repository.projection;

/** Строка «id пользователя + количество его партий» для таблицы админ-панели. */
public interface UserBatchCount {

    Long getUserId();

    long getBatchesCount();
}
