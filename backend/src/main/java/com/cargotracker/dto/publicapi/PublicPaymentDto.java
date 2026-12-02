package com.cargotracker.dto.publicapi;

import java.math.BigDecimal;

/**
 * Блок «оплата» для клиента: полная стоимость заказа, предоплата и остаток.
 * Курсов, комиссии байера и закупочных цен в юанях здесь нет намеренно.
 */
public record PublicPaymentDto(
        String currency,
        BigDecimal totalCost,
        BigDecimal prepayment,
        BigDecimal balanceDue,
        boolean fullyPaid
) {
}
