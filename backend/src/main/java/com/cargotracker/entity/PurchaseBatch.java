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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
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
import java.util.UUID;

/**
 * Партия закупки. Хранит курсы валют и комиссию байера — именно они
 * используются при пересчёте себестоимости всех товаров партии.
 */
@Entity
@Table(name = "purchase_batches",
        uniqueConstraints = @UniqueConstraint(name = "uk_batch_public_token",
                columnNames = "public_tracking_token"),
        indexes = {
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

    /**
     * Код маркировки клиента на складе в Китае: «K-104», «您的名字».
     * Нужен, чтобы кладовщик не путал посылки разных заказчиков.
     */
    @Column(name = "client_code", length = 60)
    private String clientCode;

    /**
     * Токен публичной ссылки трекинга (/track/{token}). Случайный UUID:
     * ссылка открывается без авторизации, поэтому её нельзя угадать.
     */
    @Column(name = "public_tracking_token", length = 64, unique = true)
    private String publicTrackingToken;

    /** Предоплата клиента в локальной валюте партии. Остаток = себестоимость минус предоплата. */
    @Column(name = "prepayment_local", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal prepaymentLocal = BigDecimal.ZERO;

    /** Перед первым сохранением гарантируем токен публичной ссылки. */
    @PrePersist
    void generateTrackingToken() {
        if (publicTrackingToken == null || publicTrackingToken.isBlank()) {
            publicTrackingToken = newToken();
        }
    }

    /** Служебный генератор токена: UUID без дефисов (32 hex-символа). */
    public static String newToken() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /** Возвращает существующий токен, при отсутствии создаёт новый (для старых записей). */
    public String ensureTrackingToken() {
        if (publicTrackingToken == null || publicTrackingToken.isBlank()) {
            publicTrackingToken = newToken();
        }
        return publicTrackingToken;
    }

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;
}
