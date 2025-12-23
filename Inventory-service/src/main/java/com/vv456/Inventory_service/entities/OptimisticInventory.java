package com.vv456.Inventory_service.entities;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * OptimisticInventory entity demonstrates OPTIMISTIC LOCKING.
 * Uses @Version annotation to handle concurrent modifications.
 * 
 * KEY CONCEPTS:
 * - @Version: Hibernate automatically increments this on each update
 * - If two transactions try to update the same row, the second one will fail with OptimisticLockException
 * - Better for scenarios with low contention (fewer conflicts)
 * - Doesn't block other transactions (unlike pessimistic locking)
 */
@Entity
@Table(name = "optimistic_inventory")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OptimisticInventory {

    @Id
    private Long productId;

    @Column(nullable = false)
    private Integer availableQuantity;

    @Column(nullable = false)
    private Integer reservedQuantity;
    
    /**
     * VERSION FIELD - Critical for Optimistic Locking
     * - Hibernate checks this value before updating
     * - If version doesn't match DB, throws OptimisticLockException
     * - Automatically incremented on each successful update
     */
    @Version
    private Long version;
}
