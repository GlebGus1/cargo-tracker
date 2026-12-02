package com.cargotracker.repository;

import com.cargotracker.entity.BatchItem;
import com.cargotracker.repository.projection.BatchItemTotals;
import com.cargotracker.repository.projection.UserItemTotals;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BatchItemRepository extends JpaRepository<BatchItem, Long> {

    /** Один запрос с join — чтобы не делать N+1 обращений к коробкам при отдаче таблицы. */
    @Query("select i from BatchItem i left join fetch i.box where i.batch.id = :batchId order by i.id")
    List<BatchItem> findAllByBatchId(@Param("batchId") Long batchId);

    /** Изоляция данных: позиция доступна, только если её партия принадлежит пользователю. */
    @Query("select i from BatchItem i join fetch i.batch b where i.id = :id and b.user.id = :userId")
    Optional<BatchItem> findByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    long countByBatchId(Long batchId);

    /** Сводка по позициям одним запросом: суммы уже посчитанных полем значений. */
    @Query("""
            select count(i.id)                              as itemsCount,
                   sum(i.goodsCostLocal)                    as goods,
                   sum(i.chinaShippingCostLocal)            as chinaShipping,
                   sum(i.buyerCommissionCostLocal)          as commission,
                   sum(i.cargoCostPerUnitLocal * i.quantity) as cargo,
                   sum(i.weightKgPerUnit * i.quantity)      as netWeight,
                   sum(i.unitVolumeCbm * i.quantity)         as netVolume
            from BatchItem i
            where i.batch.id = :batchId
            """)
    BatchItemTotals readTotals(@Param("batchId") Long batchId);

    /**
     * Сводка по всем позициям пользователя (экран аналитики).
     * Места (packagesExpected / packagesReceived) суммируются по накладным,
     * а не по штукам: 1 накладная может содержать несколько коробов.
     */
    @Query("""
            select count(i.id)                               as itemsCount,
                   sum(i.goodsCostLocal)                     as goods,
                   sum(i.chinaShippingCostLocal)             as chinaShipping,
                   sum(i.buyerCommissionCostLocal)           as commission,
                   sum(i.cargoCostPerUnitLocal * i.quantity) as cargo,
                   sum(i.weightKgPerUnit * i.quantity)       as netWeight,
                   sum(i.unitVolumeCbm * i.quantity)         as netVolume,
                   sum(i.totalCostLocal)                     as totalCost,
                   sum(i.packagesExpected)                   as packagesExpected,
                   sum(i.packagesReceived)                   as packagesReceived
            from BatchItem i
            where i.batch.user.id = :userId
            """)
    UserItemTotals readUserTotals(@Param("userId") Long userId);

    /**
     * Все URL фотографий партии одним запросом — нужны, чтобы при удалении
     * партии стереть и файлы на диске, а не только строки в БД.
     */
    @Query("select url from BatchItem i join i.photoUrls url where i.batch.id = :batchId")
    List<String> findPhotoUrlsByBatchId(@Param("batchId") Long batchId);
}
