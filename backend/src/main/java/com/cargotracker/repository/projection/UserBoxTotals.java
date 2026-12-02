package com.cargotracker.repository.projection;

import java.math.BigDecimal;

/** Агрегат по всем карго-коробкам пользователя (аналитика): вес брутто, объём, доставка. */
public interface UserBoxTotals {

    long getBoxesCount();

    BigDecimal getGrossWeight();

    BigDecimal getVolume();

    BigDecimal getCargoUsd();

    BigDecimal getCargoLocal();
}
