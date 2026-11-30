package com.cargotracker.repository.projection;

import java.math.BigDecimal;

/**
 * Агрегированная сводка по позициям партии (один SQL-запрос вместо
 * выборки всех товаров в память).
 */
public interface BatchItemTotals {

    long getItemsCount();

    BigDecimal getGoods();

    BigDecimal getChinaShipping();

    BigDecimal getCommission();

    BigDecimal getCargo();

    BigDecimal getNetWeight();

    /** Сумма unitVolumeCbm * quantity по всем позициям — база для тарифа $/м³. */
    BigDecimal getNetVolume();
}
