package com.cargotracker.dto.batch;

import com.cargotracker.entity.BatchStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Создание/обновление партии закупки (курсы валют и комиссия байера). */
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
        String comment
) {
}
