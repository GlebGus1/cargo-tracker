package com.cargotracker.repository.projection;

import java.math.BigDecimal;

/** Агрегированная сводка по карго-коробкам партии. */
public interface BatchBoxTotals {

    long getBoxesCount();

    BigDecimal getCargoUsd();

    BigDecimal getCargoLocal();

    BigDecimal getGrossWeight();

    BigDecimal getNetWeight();
}
