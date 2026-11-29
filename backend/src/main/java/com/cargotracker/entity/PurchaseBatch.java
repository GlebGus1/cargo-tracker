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
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Партия закупки. Хранит курсы валют и комиссию байера — именно они
 * используются при пересчёте себестоимости всех товаров партии.
 */
@Entity
@Table(name = "purchase_batches", indexes = {
        @Index(name = "idx_batch_user", columnList = "user_id"),
        @Index(name = "idx_batch_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "user")
public class PurchaseBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Владелец партии: вся выборка и изменение данных изолированы по пользователю. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private BatchStatus status = BatchStatus.DRAFT;

    /** Код локальной валюты, в которой считаются деньги (RUB, KZT, UAH...). */
    @Column(nullable = false, length = 10)
    @Builder.Default
    private String localCurrency = "RUB";

    /** Курс 1 CNY в локальной валюте. */
    @Column(name = "rate_cny_to_local", nullable = false, precision = 18, scale = 6)
    private BigDecimal rateCnyToLocal;

    /** Курс 1 USD в локальной валюте (по нему считается карго). */
    @Column(name = "rate_usd_to_local", nullable = false, precision = 18, scale = 6)
    private BigDecimal rateUsdToLocal;

    /** Комиссия байера/посредника в процентах от стоимости товара + доставки по Китаю. */
    @Column(name = "commission_percent", nullable = false, precision = 9, scale = 4)
    @Builder.Default
    private BigDecimal commissionPercent = BigDecimal.ZERO;

    @Column(length = 500)
    private String comment;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;
}
