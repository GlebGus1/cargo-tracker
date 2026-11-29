package com.cargotracker.dto.box;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Создание/обновление карго-коробки. */
public record CargoBoxRequest(

        @NotBlank(message = "Номер коробки обязателен")
        @Size(max = 60)
        String boxNumber,

        @NotNull(message = "Вес брутто обязателен")
        @DecimalMin(value = "0", message = "Вес брутто не может быть отрицательным")
        @Digits(integer = 10, fraction = 3)
        BigDecimal grossWeightKg,

        @NotNull(message = "Тариф за кг обязателен")
        @DecimalMin(value = "0", message = "Тариф не может быть отрицательным")
        @Digits(integer = 10, fraction = 4)
        BigDecimal tariffPerKgUsd,

        @NotNull(message = "Стоимость упаковки обязательна")
        @DecimalMin(value = "0")
        @Digits(integer = 10, fraction = 4)
        BigDecimal packingUsd,

        @NotNull(message = "Страховка обязательна")
        @DecimalMin(value = "0")
        @Digits(integer = 10, fraction = 4)
        BigDecimal insuranceUsd,

        @Digits(integer = 8, fraction = 2)
        BigDecimal lengthCm,

        @Digits(integer = 8, fraction = 2)
        BigDecimal widthCm,

        @Digits(integer = 8, fraction = 2)
        BigDecimal heightCm
) {
}
