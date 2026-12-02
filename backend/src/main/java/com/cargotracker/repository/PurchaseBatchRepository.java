package com.cargotracker.repository;

import com.cargotracker.entity.BatchStatus;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.repository.projection.StatusCount;
import com.cargotracker.repository.projection.UserBatchCount;
import com.cargotracker.repository.projection.UserBatchTotals;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PurchaseBatchRepository extends JpaRepository<PurchaseBatch, Long> {

    List<PurchaseBatch> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<PurchaseBatch> findByIdAndUserId(Long id, Long userId);

    /**
     * Сколько партий у пользователя — лимит тарифа FREE проверяет именно по этому числу
     * (удалённая партия освобождает место: считаем строки в таблице, а не «историю»).
     */
    long countByUserId(Long userId);

    /**
     * Поиск партии по токену публичной ссылки. Пользователь здесь ни при чём:
     * сам токен и есть доказательство доступа, поэтому изоляция по user не нужна.
     */
    Optional<PurchaseBatch> findByPublicTrackingToken(String publicTrackingToken);

    /** Аналитика: суммы по партиям пользователя одним запросом. */
    @Query("""
            select count(b.id)                as batchesCount,
                   sum(b.prepaymentLocal)     as prepayment
            from PurchaseBatch b
            where b.user.id = :userId
            """)
    UserBatchTotals readUserTotals(@Param("userId") Long userId);

    /** Аналитика: сколько партий в каждом статусе (для распределения по статусам). */
    @Query("""
            select b.status as status, count(b.id) as quantity
            from PurchaseBatch b
            where b.user.id = :userId
            group by b.status
            """)
    List<StatusCount> countByUserGroupByStatus(@Param("userId") Long userId);

    /** Валюты партий пользователя: подсказка, что суммы в разных валютах не складываются. */
    @Query("select distinct b.localCurrency from PurchaseBatch b where b.user.id = :userId order by b.localCurrency")
    List<String> findDistinctCurrenciesByUserId(@Param("userId") Long userId);

    /**
     * Админ-панель: количество партий у всех пользователей одним запросом (GROUP BY),
     * чтобы не гонять N запросов на каждую строку таблицы.
     */
    @Query("""
            select b.user.id as userId, count(b.id) as batchesCount
            from PurchaseBatch b
            group by b.user.id
            """)
    List<UserBatchCount> readBatchesCountByUser();
}
