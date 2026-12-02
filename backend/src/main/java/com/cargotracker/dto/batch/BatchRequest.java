package com.cargotracker.dto.batch;

import com.cargotracker.entity.BatchStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Создание/обновление партии закупки (курсы валют, комиссия байера, клиент).
 *
 * clientCode — код маркировки клиента на складе в Китае;
 * prepaymentLocal — предоплата клиента в локальной валюте партии (остаток
 * считается автоматически: себестоимость минус предоплата).
 */
public record BatchRequest(

        @NotBlank(message = "Название партии обязательно")
        @Size(max = 150)
        String name,

        @NotNull(message = "Статус обязателен")
        BatchStatus status,

        @NotBlank(message = "Код локальной валюты обязателен")
        @Size(min = 2, max = 10)
        String localCurrency,

        @NotNull(message = "Курс CNY обязателен")
        @DecimalMin(value = "0.000001", message = "Курс CNY должен быть больше нуля")
        @Digits(integer = 12, fraction = 6)
        BigDecimal rateCnyToLocal,

        @NotNull(message = "Курс USD обязателен")
        @DecimalMin(value = "0.000001", message = "Курс USD должен быть больше нуля")
        @Digits(integer = 12, fraction = 6)
        BigDecimal rateUsdToLocal,

        @NotNull(message = "Комиссия байера обязательна")
        @DecimalMin(value = "0", message = "Комиссия не может быть отрицательной")
        @Digits(integer = 5, fraction = 4)
        BigDecimal commissionPercent,

        @Size(max = 500)
        String comment,

        @Size(max = 60, message = "Код клиента не длиннее 60 символов")
        String clientCode,

        @DecimalMin(value = "0", message = "Предоплата не может быть отрицательной")
        @Digits(integer = 14, fraction = 2, message = "В предоплате максимум 2 знака")
        BigDecimal prepaymentLocal
) {

    /** Партия без предоплаты — законный случай, трактуем как 0. */
    public BigDecimal prepaymentOrZero() {
        return prepaymentLocal == null
                ? BigDecimal.ZERO.setScale(2, java.math.RoundingMode.HALF_UP)
                : prepaymentLocal.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    public String clientCodeOrEmpty() {
        return clientCode == null || clientCode.isBlank() ? null : clientCode.trim();
    }
}
