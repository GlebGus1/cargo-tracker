package com.cargotracker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.math.BigDecimal;

/**
 * Коробка карго-доставки. Стоимость коробки считается в USD и распределяется
 * между товарами внутри коробки пропорционально их чистому весу.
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

    /** Тариф карго за 1 кг, USD. */
    @Column(name = "tariff_per_kg_usd", nullable = false, precision = 18, scale = 4)
    @Builder.Default
    private BigDecimal tariffPerKgUsd = BigDecimal.ZERO;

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
}
