package com.cargotracker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.time.LocalDateTime;

/**
 * Пользователь системы. Пароль хранится только в виде BCrypt-хэша.
 */
@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String username;

    @Column(nullable = false, unique = true, length = 120)
    private String email;

    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Role role = Role.USER;

    /**
     * Тариф: по умолчанию у всех новый аккаунтов — FREE.
     * PRO и PRO_TRIAL выдаёт только администратор вручную (админ-панель).
     * DEFAULT в DDL 'FREE' нужен, чтобы строки, созданные до обновления схемы,
     * не остались с пустым значением после ddl-auto=update.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20,
            columnDefinition = "varchar(20) not null default 'FREE'")
    @Builder.Default
    private UserPlan plan = UserPlan.FREE;

    /**
     * До какой даты действует платный тариф (PRO или PRO_TRIAL).
     * null — тариф бесплатный (FREE) либо подписка бессрочная (так живёт ADMIN).
     * Хранится в UTC (см. hibernate.jdbc.time_zone), поэтому сравнение с «сейчас»
     * не «плывёт» из-за часового пояса сервера.
     *
     * Имя колонки осталось прежним (trial_ends_at): переименование колонки при
     * ddl-auto=update создало бы новую пустую колонку и потеряло уже выданные
     * сроки подписки. Тот же приём сознательного совместимого имени уже используется
     * в CargoBox.tariffPerKgUsd.
     */
    @Column(name = "trial_ends_at")
    private LocalDateTime subscriptionEndsAt;

    /**
     * Заблокированная учётка не может войти в систему и не может обновить токены.
     * columnDefinition с DEFAULT нужен, чтобы уже существующие строки получили false.
     */
    @Column(nullable = false, columnDefinition = "boolean not null default false")
    @Builder.Default
    private boolean blocked = false;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    /**
     * Активен ли платный тариф на момент {@code now}.
     *
     * PRO без даты окончания считается бессрочным, а PRO_TRIAL без даты — ошибочным
     * (его всегда выдаёт администратор вместе со сроком), поэтому считается истёкшим.
     */
    public boolean isSubscriptionActive(LocalDateTime now) {
        if (plan == null || plan == UserPlan.FREE) {
            return false;
        }
        if (subscriptionEndsAt == null) {
            return plan == UserPlan.PRO;
        }
        return subscriptionEndsAt.isAfter(now);
    }
}
