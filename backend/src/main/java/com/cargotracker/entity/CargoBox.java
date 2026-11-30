package com.cargotracker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Коробка карго-доставки. Стоимость коробки считается в USD и распределяется
 * между товарами внутри коробки пропорционально чистому весу (BY_WEIGHT)
 * или чистому объёму (BY_VOLUME) позиций.
 *
 * Объём (м³) считается автоматически из габаритов в см:
 *   volumeCbm = lengthCm * widthCm * heightCm / 1_000_000
 * Если габаритов нет, объём можно ввести вручную — перевозчики часто берут
 * объём «с головы» для сборных грузов.
 */
@Entity
@Table(name = "cargo_boxes",
        uniqueConstraints = @UniqueConstraint(name = "uk_box_number_per_batch",
                columnNames = {"batch_id", "box_number"}),
        indexes = @Index(name = "idx_box_batch", columnList = "batch_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "batch")
public class CargoBox {

    /** Масштаб объёма: 4 знака — это «литры» с точностью до 0.0001 м³. */
    public static final int VOLUME_SCALE = 4;
    /** Плотность считаем с точностью до сотых кг/м³. */
    public static final int DENSITY_SCALE = 2;
    /** Перевод см³ в м³: 1 м³ = 100 см * 100 см * 100 см = 1 000 000 см³. */
    private static final BigDecimal CM3_IN_ONE_CBM = new BigDecimal("1000000");
    /** Классический порог сборного груза: ниже 100 кг/м³ груз считают объёмным. */
    public static final BigDecimal BULKY_DENSITY_THRESHOLD = new BigDecimal("100");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false)
    private PurchaseBatch batch;

    /** Трек/номер коробки карго-перевозчика. */
    @Column(name = "box_number", nullable = false, length = 60)
    private String boxNumber;

    /** Вес брутто коробки (с упаковкой), кг. */
    @Column(name = "gross_weight_kg", nullable = false, precision = 18, scale = 3)
    @Builder.Default
    private BigDecimal grossWeightKg = BigDecimal.ZERO;

    /**
     * Тариф карго в USD: за 1 кг, если billingType = BY_WEIGHT, или за 1 м³,
     * если billingType = BY_VOLUME. Имя поля оставлено старым (тарiff_per_kg_usd),
     * чтобы не ломать существующую базу данных и клиентов.
     */
    @Column(name = "tariff_per_kg_usd", nullable = false, precision = 18, scale = 4)
    @Builder.Default
    private BigDecimal tariffPerKgUsd = BigDecimal.ZERO;

    /** Способ тарификации: по весу (кг) или по объёму (м³). */
    @Enumerated(EnumType.STRING)
    @Column(name = "billing_type", nullable = false, length = 20,
            // DEFAULT нужен, чтобы ddl-auto=update не оставил старые строки с пустым значением.
            columnDefinition = "varchar(20) not null default 'BY_WEIGHT'")
    @Builder.Default
    private BillingType billingType = BillingType.BY_WEIGHT;

    /** Стоимость упаковки (гофрокороб, стрейч, паллета), USD. */
    @Column(name = "packing_usd", nullable = false, precision = 18, scale = 4)
    @Builder.Default
    private BigDecimal packingUsd = BigDecimal.ZERO;

    /** Страховка коробки, USD. */
    @Column(name = "insurance_usd", nullable = false, precision = 18, scale = 4)
    @Builder.Default
    private BigDecimal insuranceUsd = BigDecimal.ZERO;

    /** Длина/ширина/высота, см — хранятся как справочные данные (объём для мультимодальных ставок). */
    @Column(name = "length_cm", precision = 12, scale = 2)
    private BigDecimal lengthCm;

    @Column(name = "width_cm", precision = 12, scale = 2)
    private BigDecimal widthCm;

    @Column(name = "height_cm", precision = 12, scale = 2)
    private BigDecimal heightCm;

    /**
     * Объём коробки, м³. Считается автоматически из габаритов, если они заданы,
     * иначе вводится вручную (см. {@link #applyVolumeFromDimensions()}).
     */
    @Column(name = "volume_cbm", nullable = false, precision = 18, scale = VOLUME_SCALE)
    @Builder.Default
    private BigDecimal volumeCbm = BigDecimal.ZERO.setScale(VOLUME_SCALE, RoundingMode.HALF_UP);

    /** Рассчитано сервисом: стоимость доставки коробки в USD. */
    @Column(name = "cargo_cost_usd", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal cargoCostUsd = BigDecimal.ZERO;

    /** Рассчитано сервисом: стоимость коробки в локальной валюте партии. */
    @Column(name = "cargo_cost_local", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal cargoCostLocal = BigDecimal.ZERO;

    /** Рассчитано сервисом: суммарный чистый вес товаров внутри коробки, кг. */
    @Column(name = "net_weight_kg", nullable = false, precision = 18, scale = 3)
    @Builder.Default
    private BigDecimal netWeightKg = BigDecimal.ZERO;

    /** Габариты важнее ручной цифры: пересчитываем объём перед каждым сохранением. */
    @PrePersist
    @PreUpdate
    void recalculateVolume() {
        applyVolumeFromDimensions();
    }

    /**
     * Если все три габарита > 0 — объём однозначно вычисляется из них и перезаписывает
     * ручную цифру. Если габаритов нет — оставаем volumeCbm как есть (ручной ввод).
     */
    public void applyVolumeFromDimensions() {
        if (hasAllDimensions()) {
            this.volumeCbm = lengthCm.multiply(widthCm).multiply(heightCm)
                    .divide(CM3_IN_ONE_CBM, VOLUME_SCALE, RoundingMode.HALF_UP);
        } else if (this.volumeCbm == null) {
            this.volumeCbm = BigDecimal.ZERO.setScale(VOLUME_SCALE, RoundingMode.HALF_UP);
        }
    }

    /** True, если заданы все три габарита > 0 — только тогда объём считается из геометрии. */
    @Transient
    public boolean hasAllDimensions() {
        return isSet(lengthCm) && isSet(widthCm) && isSet(heightCm);
    }

    /** Плотность груза: вес брутто / объём. 0, если объём не известен (защита от деления на 0). */
    @Transient
    public BigDecimal getDensityKgPerCbm() {
        BigDecimal volume = zeroIfNull(volumeCbm);
        if (volume.signum() <= 0) {
            return BigDecimal.ZERO.setScale(DENSITY_SCALE, RoundingMode.HALF_UP);
        }
        return zeroIfNull(grossWeightKg).divide(volume, DENSITY_SCALE, RoundingMode.HALF_UP);
    }

    /** Признак «объёмного» груза: перевозчику выгоднее брать тариф за м³. */
    @Transient
    public boolean isBulkyCargo() {
        return zeroIfNull(volumeCbm).signum() > 0 && getDensityKgPerCbm().signum() > 0
                && getDensityKgPerCbm().compareTo(BULKY_DENSITY_THRESHOLD) < 0;
    }

    /** Алиас тарифа: одинаково читается и для $/кг, и для $/м³ (обратная совместимость API). */
    @Transient
    public BigDecimal getTariffUsd() {
        return tariffPerKgUsd;
    }

    /** Подстраховка на случай строк из старой БД без значения: считаем BY_WEIGHT. */
    @Transient
    public BillingType billingTypeOrDefault() {
        return billingType == null ? BillingType.BY_WEIGHT : billingType;
    }

    @Transient
    public boolean isChargedByVolume() {
        return billingTypeOrDefault() == BillingType.BY_VOLUME;
    }

    private static boolean isSet(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
