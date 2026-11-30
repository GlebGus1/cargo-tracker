package com.cargotracker.dto.box;

import com.cargotracker.entity.BillingType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Создание/обновление карго-коробки.
 *
 * Тариф приезжает в JSON под именем {@code tariffUsd} (универсальное: $/кг или $/м³),
 * но старое имя {@code tariffPerKgUsd} тоже принимается — обратная совместимость.
 */
public record CargoBoxRequest(

        @NotBlank(message = "Номер коробки обязателен")
        @Size(max = 60)
        String boxNumber,

        @NotNull(message = "Вес брутто обязателен")
        @DecimalMin(value = "0", message = "Вес брутто не может быть отрицательным")
        @Digits(integer = 10, fraction = 3)
        BigDecimal grossWeightKg,

        /** Тариф: $/кг при BY_WEIGHT, $/м³ при BY_VOLUME (новое имя поля). */
        @DecimalMin(value = "0", message = "Тариф не может быть отрицательным")
        @Digits(integer = 10, fraction = 4)
        BigDecimal tariffUsd,

        /** Старое имя тарифа: оставлено, чтобы старые клиенты и фронт не падали. */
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
        BigDecimal heightCm,

        /** Ручной объём, м³. Игнорируется, если переданы все три габарита > 0. */
        @DecimalMin(value = "0", message = "Объём не может быть отрицательным")
        @Digits(integer = 10, fraction = 4)
        BigDecimal volumeCbm,

        /** null трактуется как BY_WEIGHT (значение по умолчанию). */
        BillingType billingType
) {

    /** Единая точка чтения тарифа: тариф обязан прийти хотя бы под одним именем. */
    public BigDecimal tariff() {
        return tariffUsd != null ? tariffUsd : tariffPerKgUsd;
    }

    public BillingType billingTypeOrDefault() {
        return billingType == null ? BillingType.BY_WEIGHT : billingType;
    }

    @AssertTrue(message = "Тариф обязателен: передайте tariffUsd или tariffPerKgUsd")
    public boolean isTariffPresent() {
        return tariff() != null;
    }
}
