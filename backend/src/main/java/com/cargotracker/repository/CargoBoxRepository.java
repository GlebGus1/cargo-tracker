package com.cargotracker.repository;

import com.cargotracker.entity.CargoBox;
import com.cargotracker.repository.projection.BatchBoxTotals;
import com.cargotracker.repository.projection.UserBoxTotals;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CargoBoxRepository extends JpaRepository<CargoBox, Long> {

    List<CargoBox> findByBatchIdOrderByIdAsc(Long batchId);

    @Query("select b from CargoBox b join fetch b.batch bt where b.id = :id and bt.user.id = :userId")
    Optional<CargoBox> findByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    boolean existsByBatchIdAndBoxNumber(Long batchId, String boxNumber);

    long countByBatchId(Long batchId);

    /** Сводка по коробкам партии одним запросом. */
    @Query("""
            select count(b.id)            as boxesCount,
                   sum(b.cargoCostUsd)    as cargoUsd,
                   sum(b.cargoCostLocal)  as cargoLocal,
                   sum(b.grossWeightKg)   as grossWeight,
                   sum(b.netWeightKg)     as netWeight,
                   sum(b.volumeCbm)       as volume
            from CargoBox b
            where b.batch.id = :batchId
            """)
    BatchBoxTotals readTotals(@Param("batchId") Long batchId);

    /** Сводка по всем коробкам пользователя (экран аналитики): вес брутто, объём, доставка. */
    @Query("""
            select count(b.id)            as boxesCount,
                   sum(b.grossWeightKg)   as grossWeight,
                   sum(b.volumeCbm)       as volume,
                   sum(b.cargoCostUsd)    as cargoUsd,
                   sum(b.cargoCostLocal)  as cargoLocal
            from CargoBox b
            where b.batch.user.id = :userId
            """)
    UserBoxTotals readUserTotals(@Param("userId") Long userId);
}
