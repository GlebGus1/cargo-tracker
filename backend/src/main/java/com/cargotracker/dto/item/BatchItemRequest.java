package com.cargotracker.dto.item;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Создание/обновление позиции товара в партии.
 *
 * packagesExpected / packagesReceived — учёт мест по накладной («2/5»):
 * сколько коробов ждали и сколько реально приняли на складе.
 * null трактуется как 1, чтобы старые клиенты не посылали новые поля.
 */
public record BatchItemRequest(

        @NotBlank(message = "Название товара обязательно")
        @Size(max = 200)
        String name,

        @Size(max = 120)
        String sku,

        @NotNull(message = "Цена в юанях обязательна")
        @DecimalMin(value = "0", message = "Цена не может быть отрицательной")
        @Digits(integer = 12, fraction = 4)
        BigDecimal unitPriceCny,

        @NotNull(message = "Количество обязательно")
        @Min(value = 1, message = "Минимум 1 штука")
        @Max(value = 1_000_000, message = "Слишком большое количество")
        Integer quantity,

        @NotNull(message = "Доставка по Китаю обязательна (0, если бесплатная)")
        @DecimalMin(value = "0", message = "Доставка не может быть отрицательной")
        @Digits(integer = 12, fraction = 4)
        BigDecimal chinaShippingCny,

        @NotNull(message = "Вес 1 шт. обязателен")
        @DecimalMin(value = "0", message = "Вес не может быть отрицательным")
        @Digits(integer = 10, fraction = 6)
        BigDecimal weightKgPerUnit,

        /** Объём 1 шт. нетто, м³. Нужен для тарификации коробки BY_VOLUME; null = 0. */
        @DecimalMin(value = "0", message = "Объём не может быть отрицательным")
        @Digits(integer = 10, fraction = 6)
        BigDecimal unitVolumeCbm,

        @Size(max = 80)
        String chinaTrackingNo,

        @Size(max = 500)
        String comment,

        /** null = позиция не привязана к коробке карго. */
        Long boxId,

        @Min(value = 0, message = "Ожидаемых мест не может быть отрицательным")
        @Max(value = 100_000, message = "Слишком много ожидаемых мест")
        Integer packagesExpected,

        @Min(value = 0, message = "Принятых мест не может быть отрицательным")
        @Max(value = 100_000, message = "Слишком много принятых мест")
        Integer packagesReceived
) {

    /** Значение по умолчанию, если поле не пришло (обратная совместимость со старым фронтом). */
    public int expectedOrDefault() {
        return packagesExpected == null ? 1 : packagesExpected;
    }

    public int receivedOrDefault() {
        return packagesReceived == null ? expectedOrDefault() : packagesReceived;
    }
}
