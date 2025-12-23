package com.vv456.Inventory_service.repository;

import com.vv456.Inventory_service.entities.OptimisticInventory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repository for OptimisticInventory - uses optimistic locking via @Version
 * No explicit locks needed - version checking handles concurrency
 */
@Repository
public interface OptimisticInventoryRepository extends JpaRepository<OptimisticInventory, Long> {
}
