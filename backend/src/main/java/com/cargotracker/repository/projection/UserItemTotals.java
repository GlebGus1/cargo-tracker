package com.cargotracker.repository.projection;

import java.math.BigDecimal;

/**
 * Агрегат по всем позициям товаров пользователя (аналитика).
 * Значения sum() равны null, если позиций нет — сервис обязан это учесть.
 */
public interface UserItemTotals {

    long getItemsCount();

    BigDecimal getGoods();

    BigDecimal getChinaShipping();

    BigDecimal getCommission();

    BigDecimal getCargo();

    BigDecimal getNetWeight();

    BigDecimal getNetVolume();

    BigDecimal getTotalCost();

    BigDecimal getPackagesExpected();

    BigDecimal getPackagesReceived();
}
