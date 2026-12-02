package com.cargotracker.repository.projection;

import com.cargotracker.entity.BatchStatus;

/** Строка «статус + количество партий» для аналитики. */
public interface StatusCount {

    BatchStatus getStatus();

    long getQuantity();
}
