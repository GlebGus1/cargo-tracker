package com.cargotracker.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Товар (позиция) внутри партии закупки.
 * Поля costPerUnitLocal / totalCostLocal — результат работы CostCalculationService.
 *
 * Фотофиксация (фото товара, фото накладной, фото на весах) хранится списком
 * относительных URL вида /api/files/batches/12/8-3f14c.jpg: сами файлы лежат
 * на диске в ./uploads/batches/12/, а в таблице — только путь.
 * Отдельная таблица batch_item_photos создаётся Hibernate автоматически.
 */
@Entity
@Table(name = "batch_items", indexes = {
        @Index(name = "idx_item_batch", columnList = "batch_id"),
        @Index(name = "idx_item_box", columnList = "box_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"batch", "box"})
public class BatchItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false)
    private PurchaseBatch batch;

    /** Коробка карго, в которой едет позиция. null = позиция ещё не упакована. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "box_id")
    private CargoBox box;

    @Column(nullable = false, length = 200)
    private String name;

    /** Артикул/ссылка на 1688 или Taobao. */
    @Column(length = 120)
    private String sku;

    /** Закупочная цена за 1 шт. в юанях (CNY). */
    @Column(name = "unit_price_cny", nullable = false, precision = 18, scale = 4)
    private BigDecimal unitPriceCny;

    @Column(nullable = false)
    @Builder.Default
    private Integer quantity = 1;

    /** Доставка по Китаю (продавец -> склад байера) по всей позиции, CNY. */
    @Column(name = "china_shipping_cny", nullable = false, precision = 18, scale = 4)
    @Builder.Default
    private BigDecimal chinaShippingCny = BigDecimal.ZERO;

    /** Вес 1 шт. нетто, кг. Участвует в распределении стоимости коробки при BY_WEIGHT. */
    @Column(name = "weight_kg_per_unit", nullable = false, precision = 18, scale = 6)
    @Builder.Default
    private BigDecimal weightKgPerUnit = BigDecimal.ZERO;

    /**
     * Объём 1 шт. нетто, м³. Участвует в распределении стоимости коробки при BY_VOLUME.
     * Пример: коробка 40×30×20 см = 0.024 м³ на 1 штуку.
     */
    @Column(name = "unit_volume_cbm", nullable = false, precision = 18, scale = 6)
    @Builder.Default
    private BigDecimal unitVolumeCbm = BigDecimal.ZERO.setScale(6, java.math.RoundingMode.HALF_UP);

    /** Трек-номер внутренней доставки по Китаю. */
    @Column(name = "china_tracking_no", length = 80)
    private String chinaTrackingNo;

    @Column(length = 500)
    private String comment;

    // --- Расчётные поля (заполняются CostCalculationService) ---

    /** Стоимость товара в локальной валюте: unitPriceCny * quantity * курс CNY. */
    @Column(name = "goods_cost_local", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal goodsCostLocal = BigDecimal.ZERO;

    /** Доставка по Китаю в локальной валюте. */
    @Column(name = "china_shipping_cost_local", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal chinaShippingCostLocal = BigDecimal.ZERO;

    /** Комиссия байера по позиции в локальной валюте. */
    @Column(name = "buyer_commission_cost_local", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal buyerCommissionCostLocal = BigDecimal.ZERO;

    /** Себестоимость 1 шт. в локальной валюте: товар + доставка КНР + комиссия + карго. */
    @Column(name = "cost_per_unit_local", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal costPerUnitLocal = BigDecimal.ZERO;

    /** Карго-составляющая на 1 шт. в локальной валюте. */
    @Column(name = "cargo_cost_per_unit_local", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal cargoCostPerUnitLocal = BigDecimal.ZERO;

    /** Полная себестоимость позиции (costPerUnitLocal * quantity). */
    @Column(name = "total_cost_local", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal totalCostLocal = BigDecimal.ZERO;

    /** Сколько мест (коробов/посылок) ожидается по этой накладной. */
    @Column(name = "packages_expected", nullable = false)
    @Builder.Default
    private Integer packagesExpected = 1;

    /** Сколько мест реально принято на складе. Если меньше ожидаемого — фронт подсвечивает строку. */
    @Column(name = "packages_received", nullable = false)
    @Builder.Default
    private Integer packagesReceived = 1;

    /**
     * Относительные URL фотографий позиции. Порядок фиксируется колонкой photo_index,
     * чтобы первая фотография стабильно попадала в Excel-отчёт.
     * Коллекция ленивая: доступ только внутри транзакционных сервисов.
     */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "batch_item_photos",
            joinColumns = @JoinColumn(name = "item_id", foreignKey = @ForeignKey(name = "fk_item_photos_item")))
    @OrderColumn(name = "photo_index")
    @Column(name = "url", nullable = false, length = 300)
    @Builder.Default
    private List<String> photoUrls = new ArrayList<>();

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
