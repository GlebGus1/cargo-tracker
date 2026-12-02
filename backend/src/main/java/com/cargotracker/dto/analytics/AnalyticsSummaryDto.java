package com.cargotracker.dto.analytics;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Сводка для экрана аналитики пользователя.
 *
 * ДВА ВАЖНЫХ МОМЕНТА для понимания цифр:
 * 1) суммы в локальной валюте складываются по всем партиям пользователя, поэтому
 *    если партии ведутся в разных валютах — sums это «каша»; список currencies
 *    показывает, какие валюты участвуют (фронт выводит предупреждение);
 * 2) средние ставки считаем как «сумма / суммарный вес (объём)» — это именно
 *    средняя ставка по всем коробкам, а не среднее арифметическое тарифов.
 */
public record AnalyticsSummaryDto(
        long batchesCount,
        /** Количество партий по каждому статусу (ключ — имя BatchStatus). */
        Map<String, Long> batchesByStatus,
        int itemsCount,
        int boxesCount,

        BigDecimal netWeightKg,
        BigDecimal grossWeightKg,
        BigDecimal netVolumeCbm,
        BigDecimal boxVolumeCbm,

        BigDecimal goodsCost,
        BigDecimal chinaShippingCost,
        BigDecimal buyerCommissionCost,
        BigDecimal cargoCost,
        BigDecimal totalCost,

        BigDecimal prepayment,
        BigDecimal balanceDue,
        BigDecimal overpaid,

        /** Карго-доставка в USD — сумма по всем коробкам. */
        BigDecimal cargoCostUsd,
        /** Средняя ставка карго: USD / кг брутто. */
        BigDecimal averageTariffPerKgUsd,
        /** Средняя ставка карго: локальная валюта / кг брутто. */
        BigDecimal averageCargoCostPerKgLocal,
        /** Средняя ставка карго: локальная валюта / м³ коробок. */
        BigDecimal averageCargoCostPerCbmLocal,
        /** Полная себестоимость на 1 кг нетто (локальная валюта). */
        BigDecimal averageTotalCostPerKgLocal,

        int packagesExpected,
        int packagesReceived,

        /** Валюты всех партий пользователя — подсказка, если суммы нельзя складывать. */
        List<String> currencies
) {
}
