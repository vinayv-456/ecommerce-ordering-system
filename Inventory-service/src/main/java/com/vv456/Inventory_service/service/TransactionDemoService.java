package com.vv456.Inventory_service.service;

import com.vv456.Inventory_service.entities.Inventory;
import com.vv456.Inventory_service.entities.OptimisticInventory;
import com.vv456.Inventory_service.repository.InventoryRepository;
import com.vv456.Inventory_service.repository.OptimisticInventoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * ==================================================================================
 * TRANSACTION DEMO SERVICE - HANDS-ON LEARNING
 * ==================================================================================
 * 
 * This service demonstrates key transaction concepts:
 * 1. PROPAGATION LEVELS - How transactions are created/reused
 * 2. ISOLATION LEVELS - What data transactions can see
 * 3. LOCKING STRATEGIES - Optimistic vs Pessimistic
 * 
 * Use the integration tests to see these concepts in action!
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TransactionDemoService {

    private final InventoryRepository inventoryRepository;
    private final OptimisticInventoryRepository optimisticInventoryRepository;

    // ==================================================================================
    // SECTION 1: PROPAGATION LEVELS
    // ==================================================================================
    
    /**
     * PROPAGATION.REQUIRED (DEFAULT)
     * - If transaction exists, join it
     * - If no transaction exists, create new one
     * - Most common scenario
     * 
     * Example: If caller has transaction, this method uses the same transaction
     * If caller has no transaction, Spring creates one for this method
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public void propagationRequired(Long productId, Integer quantity) {
        log.info("=== REQUIRED: Using existing transaction or creating new one ===");
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        inventory.setAvailableQuantity(inventory.getAvailableQuantity() - quantity);
        inventoryRepository.save(inventory);
        log.info("REQUIRED: Updated inventory in same transaction");
    }

    /**
     * PROPAGATION.REQUIRES_NEW
     * - Always creates a NEW transaction
     * - Suspends existing transaction (if any)
     * - Commits/Rollbacks independently
     * 
     * Use Case: Logging operations that should persist even if main transaction fails
     * Example: Audit logs, event tracking
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void propagationRequiresNew(Long productId, Integer quantity) {
        log.info("=== REQUIRES_NEW: Creating new independent transaction ===");
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        inventory.setAvailableQuantity(inventory.getAvailableQuantity() - quantity);
        inventoryRepository.save(inventory);
        log.info("REQUIRES_NEW: Updated in new transaction (independent of caller)");
    }

    /**
     * PROPAGATION.MANDATORY
     * - MUST be called within existing transaction
     * - Throws exception if no transaction exists
     * 
     * Use Case: Methods that should never run without transaction
     * Example: Critical data updates that must be part of larger transaction
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void propagationMandatory(Long productId, Integer quantity) {
        log.info("=== MANDATORY: Must be called within existing transaction ===");
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        inventory.setAvailableQuantity(inventory.getAvailableQuantity() - quantity);
        inventoryRepository.save(inventory);
        log.info("MANDATORY: Updated in caller's transaction");
    }

    /**
     * PROPAGATION.NEVER
     * - Must NOT be called within a transaction
     * - Throws exception if transaction exists
     * 
     * Use Case: Read-only operations that don't need transaction overhead
     * Example: Simple lookups, reporting queries
     */
    @Transactional(propagation = Propagation.NEVER)
    public Integer propagationNever(Long productId) {
        log.info("=== NEVER: Must be called without transaction ===");
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        return inventory.getAvailableQuantity();
    }

    /**
     * PROPAGATION.SUPPORTS
     * - If transaction exists, join it
     * - If no transaction, execute non-transactionally
     * 
     * Use Case: Flexible methods that work both ways
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public Integer propagationSupports(Long productId) {
        log.info("=== SUPPORTS: Works with or without transaction ===");
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        return inventory.getAvailableQuantity();
    }

    /**
     * PROPAGATION.NOT_SUPPORTED
     * - Always executes non-transactionally
     * - Suspends existing transaction if any
     * 
     * Use Case: Operations that shouldn't be part of transaction
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Integer propagationNotSupported(Long productId) {
        log.info("=== NOT_SUPPORTED: Suspends transaction and executes without it ===");
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        return inventory.getAvailableQuantity();
    }

    // ==================================================================================
    // SECTION 2: ISOLATION LEVELS
    // ==================================================================================

    /**
     * ISOLATION.READ_UNCOMMITTED (Lowest isolation)
     * - Can read uncommitted changes from other transactions (DIRTY READ)
     * - Fastest but least safe
     * 
     * Problems: Dirty reads, non-repeatable reads, phantom reads
     * 
     * WARNING: MySQL InnoDB doesn't support this - defaults to READ_COMMITTED
     */
    @Transactional(isolation = Isolation.READ_UNCOMMITTED)
    public Integer readUncommitted(Long productId) {
        log.info("=== READ_UNCOMMITTED: Can see uncommitted changes (dirty reads) ===");
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        return inventory.getAvailableQuantity();
    }

    /**
     * ISOLATION.READ_COMMITTED (DEFAULT for most databases)
     * - Only reads committed data
     * - Prevents dirty reads
     * - But same row might return different values if read multiple times
     * 
     * Problems: Non-repeatable reads, phantom reads
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Integer readCommitted(Long productId) {
        log.info("=== READ_COMMITTED: Only sees committed data ===");
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        log.info("First read: {}", inventory.getAvailableQuantity());
        
        // If another transaction commits changes here, next read will see them
        try { Thread.sleep(100); } catch (InterruptedException e) {}
        
        inventory = inventoryRepository.findById(productId).orElseThrow();
        log.info("Second read: {} (might be different!)", inventory.getAvailableQuantity());
        return inventory.getAvailableQuantity();
    }

    /**
     * ISOLATION.REPEATABLE_READ (MySQL InnoDB DEFAULT)
     * - Same row always returns same data within transaction
     * - Prevents dirty reads and non-repeatable reads
     * - But new rows might appear (phantom reads)
     * 
     * MySQL uses MVCC (Multi-Version Concurrency Control) - creates snapshot
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Integer repeatableRead(Long productId) {
        log.info("=== REPEATABLE_READ: Same row returns same value ===");
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        Integer firstRead = inventory.getAvailableQuantity();
        log.info("First read: {}", firstRead);
        
        // Even if another transaction commits changes, we'll see the same value
        try { Thread.sleep(100); } catch (InterruptedException e) {}
        
        inventory = inventoryRepository.findById(productId).orElseThrow();
        Integer secondRead = inventory.getAvailableQuantity();
        log.info("Second read: {} (guaranteed same!)", secondRead);
        return secondRead;
    }

    /**
     * ISOLATION.SERIALIZABLE (Highest isolation)
     * - Completely isolates transaction
     * - Prevents all anomalies: dirty reads, non-repeatable reads, phantom reads
     * - Uses range locks - slowest but safest
     * 
     * Use Case: Critical financial transactions, reports requiring perfect consistency
     */
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public Integer serializable(Long productId) {
        log.info("=== SERIALIZABLE: Complete isolation (like running transactions one by one) ===");
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        return inventory.getAvailableQuantity();
    }

    // ==================================================================================
    // SECTION 3: LOCKING STRATEGIES
    // ==================================================================================

    /**
     * PESSIMISTIC LOCKING
     * - Locks row immediately when reading
     * - Other transactions must wait
     * - Prevents lost updates
     * 
     * Use Case: High contention scenarios (e.g., limited stock items)
     * Example: Black Friday sales, concert tickets
     */
    @Transactional
    public void pessimisticLockingExample(Long productId, Integer quantity) {
        log.info("=== PESSIMISTIC LOCKING: Locks row immediately ===");
        
        // This findByProductIdForUpdate uses PESSIMISTIC_WRITE lock
        // Other transactions trying to read this row will WAIT
        Inventory inventory = inventoryRepository.findByProductIdForUpdate(productId)
                .orElseThrow();
        
        log.info("Row locked! Other transactions are waiting...");
        
        // Simulate some processing time
        try { Thread.sleep(100); } catch (InterruptedException e) {}
        
        inventory.setAvailableQuantity(inventory.getAvailableQuantity() - quantity);
        inventoryRepository.save(inventory);
        
        log.info("Update complete, lock will be released on commit");
        // Lock released when transaction commits
    }

    /**
     * OPTIMISTIC LOCKING
     * - Doesn't lock row when reading
     * - Checks version before updating
     * - Fails if someone else updated meanwhile
     * 
     * Use Case: Low contention scenarios (fewer conflicts)
     * Example: User profile updates, content editing
     */
    @Transactional
    public boolean optimisticLockingExample(Long productId, Integer quantity) {
        log.info("=== OPTIMISTIC LOCKING: No lock on read, version check on update ===");
        
        try {
            // No lock - other transactions can read/update simultaneously
            OptimisticInventory inventory = optimisticInventoryRepository.findById(productId)
                    .orElseThrow();
            
            log.info("Read inventory (version: {}), no lock", inventory.getVersion());
            
            // Simulate some processing time
            try { Thread.sleep(100); } catch (InterruptedException e) {}
            
            inventory.setAvailableQuantity(inventory.getAvailableQuantity() - quantity);
            
            // If another transaction updated this row, version won't match
            // This will throw OptimisticLockException
            optimisticInventoryRepository.save(inventory);
            
            log.info("Update successful! New version: {}", inventory.getVersion());
            return true;
            
        } catch (ObjectOptimisticLockingFailureException e) {
            log.warn("OPTIMISTIC LOCK FAILURE: Someone else updated this row! Need to retry");
            return false;
        }
    }

    // ==================================================================================
    // SECTION 4: PRACTICAL SCENARIOS
    // ==================================================================================

    /**
     * LOST UPDATE PROBLEM - Demonstration
     * Without proper locking, updates can be lost
     */
    @Transactional
    public void demonstrateLostUpdate(Long productId, Integer quantity) {
        log.info("=== LOST UPDATE DEMO: Reading without lock ===");
        
        // Read without lock
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        Integer currentQty = inventory.getAvailableQuantity();
        log.info("Read quantity: {}", currentQty);
        
        // Simulate processing delay - another transaction might update here
        try { Thread.sleep(200); } catch (InterruptedException e) {}
        
        // Update based on old value - might overwrite other changes!
        inventory.setAvailableQuantity(currentQty - quantity);
        inventoryRepository.save(inventory);
        log.info("Updated to: {} (might have lost other updates!)", currentQty - quantity);
    }

    /**
     * NESTED TRANSACTION SCENARIO
     * Outer transaction calls inner transaction with REQUIRES_NEW
     */
    @Transactional
    public void outerTransaction(Long productId, Integer quantity) {
        log.info("=== OUTER TRANSACTION: Starting ===");
        
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        inventory.setAvailableQuantity(inventory.getAvailableQuantity() - quantity);
        inventoryRepository.save(inventory);
        log.info("Outer: Updated inventory");
        
        // Call inner transaction
        try {
            innerTransactionRequiresNew(productId, 1);
        } catch (Exception e) {
            log.error("Inner transaction failed, but outer continues!");
        }
        
        log.info("=== OUTER TRANSACTION: Committing ===");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void innerTransactionRequiresNew(Long productId, Integer quantity) {
        log.info("=== INNER TRANSACTION (REQUIRES_NEW): Starting new transaction ===");
        
        Inventory inventory = inventoryRepository.findById(productId).orElseThrow();
        inventory.setReservedQuantity(inventory.getReservedQuantity() + quantity);
        inventoryRepository.save(inventory);
        
        // Even if we throw exception here, inner transaction has already committed
        log.info("=== INNER TRANSACTION: Committing independently ===");
    }

    /**
     * DEADLOCK DEMONSTRATION
     * Two transactions trying to lock resources in opposite order
     */
    @Transactional
    public void acquireLockProductA_ThenB(Long productIdA, Long productIdB) {
        log.info("=== Transaction 1: Locking Product {} first ===", productIdA);
        
        Inventory invA = inventoryRepository.findByProductIdForUpdate(productIdA).orElseThrow();
        log.info("Transaction 1: Got lock on Product {}", productIdA);
        
        try { Thread.sleep(100); } catch (InterruptedException e) {}
        
        log.info("Transaction 1: Now trying to lock Product {}...", productIdB);
        Inventory invB = inventoryRepository.findByProductIdForUpdate(productIdB).orElseThrow();
        log.info("Transaction 1: Got lock on Product {}", productIdB);
    }

    @Transactional
    public void acquireLockProductB_ThenA(Long productIdA, Long productIdB) {
        log.info("=== Transaction 2: Locking Product {} first ===", productIdB);
        
        Inventory invB = inventoryRepository.findByProductIdForUpdate(productIdB).orElseThrow();
        log.info("Transaction 2: Got lock on Product {}", productIdB);
        
        try { Thread.sleep(100); } catch (InterruptedException e) {}
        
        log.info("Transaction 2: Now trying to lock Product {}...", productIdA);
        Inventory invA = inventoryRepository.findByProductIdForUpdate(productIdA).orElseThrow();
        log.info("Transaction 2: Got lock on Product {}", productIdA);
    }
}
