package com.cargotracker.repository;

import com.cargotracker.entity.PurchaseBatch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PurchaseBatchRepository extends JpaRepository<PurchaseBatch, Long> {

    List<PurchaseBatch> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<PurchaseBatch> findByIdAndUserId(Long id, Long userId);
}
