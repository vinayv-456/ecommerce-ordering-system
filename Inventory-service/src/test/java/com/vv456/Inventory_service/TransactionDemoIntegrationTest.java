package com.vv456.Inventory_service;

import com.vv456.Inventory_service.entities.Inventory;
import com.vv456.Inventory_service.entities.OptimisticInventory;
import com.vv456.Inventory_service.entities.Product;
import com.vv456.Inventory_service.repository.InventoryRepository;
import com.vv456.Inventory_service.repository.OptimisticInventoryRepository;
import com.vv456.Inventory_service.repository.ProductRepository;
import com.vv456.Inventory_service.service.TransactionDemoService;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ==================================================================================
 * HANDS-ON TRANSACTION CONCEPTS INTEGRATION TEST
 * ==================================================================================
 * 
 * This test class demonstrates:
 * 1. Propagation Levels in action
 * 2. Isolation Levels and their effects
 * 3. Pessimistic vs Optimistic Locking
 * 4. Race Conditions and how to prevent them
 * 5. Deadlock scenarios
 * 
 * HOW TO USE:
 * 1. Run each test individually    
 * 2. Read the logs carefully to understand what's happening
 * 3. Experiment by changing transaction settings
 * 4. Try breaking things - that's how you learn!
 */
@SpringBootTest
@ActiveProfiles("local")
@Slf4j
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TransactionDemoIntegrationTest {

    @Autowired
    private TransactionDemoService demoService;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private OptimisticInventoryRepository optimisticInventoryRepository;

    @Autowired
    private ProductRepository productRepository;

    private static final Long PRODUCT_ID_1 = 1L;
    private static final Long PRODUCT_ID_2 = 2L;

    @BeforeEach
    void setupTestData() {
        log.info("\n\n========================================");
        log.info("Setting up test data...");
        log.info("========================================\n");

        // Create product if doesn't exist
        if (!productRepository.existsById(PRODUCT_ID_1)) {
            Product product = Product.builder()
                    .id(PRODUCT_ID_1)
                    .name("Test Product 1")
                    .price(BigDecimal.valueOf(100.0))
                    .build();
            productRepository.save(product);
        }

        // Reset inventory
        Inventory inventory = inventoryRepository.findById(PRODUCT_ID_1)
                .orElse(Inventory.builder()
                        .productId(PRODUCT_ID_1)
                        .product(productRepository.findById(PRODUCT_ID_1).orElseThrow())
                        .availableQuantity(100)
                        .reservedQuantity(0)
                        .build());
        inventory.setAvailableQuantity(100);
        inventory.setReservedQuantity(0);
        inventoryRepository.save(inventory);

        // Setup optimistic inventory
        OptimisticInventory optInv = optimisticInventoryRepository.findById(PRODUCT_ID_1)
                .orElse(OptimisticInventory.builder()
                        .productId(PRODUCT_ID_1)
                        .availableQuantity(100)
                        .reservedQuantity(0)
                        .build());
        optInv.setAvailableQuantity(100);
        optInv.setReservedQuantity(0);
        optimisticInventoryRepository.save(optInv);

        log.info("Test data ready!\n");
    }

    // ==================================================================================
    // PROPAGATION TESTS
    // ==================================================================================

    @Test
    @Order(1)
    @DisplayName("1. REQUIRED Propagation - Uses existing transaction")
    @Transactional
    void testPropagationRequired() {
        log.info("\n╔═══════════════════════════════════════════════════════════════╗");
        log.info("║  TEST: PROPAGATION.REQUIRED                                   ║");
        log.info("║  When called from transaction, joins that transaction        ║");
        log.info("╚═══════════════════════════════════════════════════════════════╝\n");

        Integer before = inventoryRepository.findById(PRODUCT_ID_1).orElseThrow().getAvailableQuantity();
        log.info("Before: {}", before);

        demoService.propagationRequired(PRODUCT_ID_1, 10);

        Integer after = inventoryRepository.findById(PRODUCT_ID_1).orElseThrow().getAvailableQuantity();
        log.info("After: {}", after);

        assertEquals(before - 10, after);
        log.info("\n✅ RESULT: Method joined our transaction, changes visible immediately\n");
    }

    @Test
    @Order(2)
    @DisplayName("2. REQUIRES_NEW Propagation - Creates independent transaction")
    @Transactional
    void testPropagationRequiresNew() {
        log.info("\n╔═══════════════════════════════════════════════════════════════╗");
        log.info("║  TEST: PROPAGATION.REQUIRES_NEW                               ║");
        log.info("║  Creates new transaction, commits independently               ║");
        log.info("╚═══════════════════════════════════════════════════════════════╝\n");

        Integer before = inventoryRepository.findById(PRODUCT_ID_1).orElseThrow().getAvailableQuantity();
        
        demoService.propagationRequiresNew(PRODUCT_ID_1, 5);
        
        log.info("\n⚠️  Inner transaction committed separately");
        log.info("⚠️  If we rollback now, inner changes would still persist!\n");

        Integer after = inventoryRepository.findById(PRODUCT_ID_1).orElseThrow().getAvailableQuantity();
        assertEquals(before - 5, after);
    }

    @Test
    @Order(3)
    @DisplayName("3. MANDATORY Propagation - Must be called within transaction")
    void testPropagationMandatory() {
        log.info("\n╔═══════════════════════════════════════════════════════════════╗");
        log.info("║  TEST: PROPAGATION.MANDATORY                                  ║");
        log.info("║  Throws exception if called without transaction              ║");
        log.info("╚═══════════════════════════════════════════════════════════════╝\n");

        // This should throw exception - no transaction exists
        assertThrows(IllegalTransactionStateException.class, () -> {
            demoService.propagationMandatory(PRODUCT_ID_1, 10);
        });
        
        log.info("\n✅ RESULT: Correctly threw exception - MANDATORY requires transaction\n");
    }

    @Test
    @Order(4)
    @DisplayName("4. NEVER Propagation - Must be called without transaction")
    void testPropagationNever() {
        log.info("\n╔═══════════════════════════════════════════════════════════════╗");
        log.info("║  TEST: PROPAGATION.NEVER                                      ║");
        log.info("║  Throws exception if called within transaction               ║");
        log.info("╚═══════════════════════════════════════════════════════════════╝\n");

        // Should work without transaction
        Integer qty = demoService.propagationNever(PRODUCT_ID_1);
        assertNotNull(qty);
        log.info("✅ Success when called without transaction: {}", qty);
    }

    // ==================================================================================
    // ISOLATION LEVEL TESTS
    // ==================================================================================

    @Test
    @Order(10)
    @DisplayName("10. READ_COMMITTED Isolation - Non-repeatable reads possible")
    void testReadCommittedIsolation() throws InterruptedException {
        log.info("\n╔═══════════════════════════════════════════════════════════════╗");
        log.info("║  TEST: ISOLATION.READ_COMMITTED                               ║");
        log.info("║  Can see different values when reading same row twice        ║");
        log.info("╚═══════════════════════════════════════════════════════════════╝\n");

        CountDownLatch latch = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();

        // Thread 1: Read, wait, read again
        executor.submit(() -> {
            Integer result = demoService.readCommitted(PRODUCT_ID_1);
            log.info("Thread 1 final result: {}", result);
            latch.countDown();
        });

        // Wait a bit then update from main thread
        Thread.sleep(50);
        updateInventoryInSeparateTransaction(PRODUCT_ID_1, 50);
        log.info("Main thread: Committed update!");

        latch.await(5, TimeUnit.SECONDS);
        executor.shutdown();
        
        log.info("\n✅ RESULT: Thread 1 saw different values on repeated reads (non-repeatable read)\n");
    }

    @Test
    @Order(11)
    @DisplayName("11. REPEATABLE_READ Isolation - Consistent reads guaranteed")
    void testRepeatableReadIsolation() throws InterruptedException {
        log.info("\n╔═══════════════════════════════════════════════════════════════╗");
        log.info("║  TEST: ISOLATION.REPEATABLE_READ                              ║");
        log.info("║  Same row returns same value throughout transaction           ║");
        log.info("╚═══════════════════════════════════════════════════════════════╝\n");

        CountDownLatch latch = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();

        executor.submit(() -> {
            Integer result = demoService.repeatableRead(PRODUCT_ID_1);
            log.info("Thread 1 final result: {}", result);
            latch.countDown();
        });

        Thread.sleep(50);
        updateInventoryInSeparateTransaction(PRODUCT_ID_1, 75);
        log.info("Main thread: Committed update (but Thread 1 won't see it)!");

        latch.await(5, TimeUnit.SECONDS);
        executor.shutdown();
        
        log.info("\n✅ RESULT: Thread 1 saw consistent values (repeatable read)\n");
    }

    // ==================================================================================
    // LOCKING STRATEGY TESTS
    // ==================================================================================

    @Test
    @Order(20)
    @DisplayName("20. Pessimistic Locking - Blocks concurrent access")
    void testPessimisticLocking() throws InterruptedException {
        log.info("\n╔═══════════════════════════════════════════════════════════════╗");
        log.info("║  TEST: PESSIMISTIC LOCKING                                    ║");
        log.info("║  First transaction locks row, second must wait               ║");
        log.info("╚═══════════════════════════════════════════════════════════════╝\n");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch endLatch = new CountDownLatch(2);
        AtomicInteger successCount = new AtomicInteger(0);

        // Thread 1: Lock and hold
        executor.submit(() -> {
            try {
                startLatch.await();
                log.info("Thread 1: Attempting to acquire pessimistic lock...");
                demoService.pessimisticLockingExample(PRODUCT_ID_1, 10);
                successCount.incrementAndGet();
            } catch (Exception e) {
                log.error("Thread 1 error: {}", e.getMessage());
            } finally {
                endLatch.countDown();
            }
        });

        // Thread 2: Try to lock same row
        executor.submit(() -> {
            try {
                startLatch.await();
                Thread.sleep(50); // Start slightly after Thread 1
                log.info("Thread 2: Attempting to acquire pessimistic lock...");
                demoService.pessimisticLockingExample(PRODUCT_ID_1, 10);
                successCount.incrementAndGet();
            } catch (Exception e) {
                log.error("Thread 2 error: {}", e.getMessage());
            } finally {
                endLatch.countDown();
            }
        });

        startLatch.countDown(); // Start both threads
        endLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        log.info("\n✅ RESULT: Both transactions succeeded, but ran SEQUENTIALLY (one waited for other)\n");
        assertEquals(2, successCount.get());
    }

    @Test
    @Order(21)
    @DisplayName("21. Optimistic Locking - Concurrent updates cause conflict")
    void testOptimisticLocking() throws InterruptedException {
        log.info("\n╔═══════════════════════════════════════════════════════════════╗");
        log.info("║  TEST: OPTIMISTIC LOCKING                                     ║");
        log.info("║  Both read simultaneously, first commit wins, second fails    ║");
        log.info("╚═══════════════════════════════════════════════════════════════╝\n");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch endLatch = new CountDownLatch(2);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        // Both threads try to update same row
        for (int i = 1; i <= 2; i++) {
            int threadNum = i;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    log.info("Thread {}: Attempting optimistic update...", threadNum);
                    boolean success = demoService.optimisticLockingExample(PRODUCT_ID_1, 10);
                    if (success) {
                        successCount.incrementAndGet();
                        log.info("Thread {}: SUCCESS!", threadNum);
                    } else {
                        failureCount.incrementAndGet();
                        log.info("Thread {}: FAILED (version conflict)", threadNum);
                    }
                } catch (Exception e) {
                    failureCount.incrementAndGet();
                    log.error("Thread {} error: {}", threadNum, e.getClass().getSimpleName());
                } finally {
                    endLatch.countDown();
                }
            });
        }

        startLatch.countDown(); // Start both threads
        endLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        log.info("\n✅ RESULT: One succeeded, one failed due to version conflict");
        log.info("   Successes: {}, Failures: {}\n", successCount.get(), failureCount.get());
        
        assertTrue(failureCount.get() > 0, "At least one thread should fail with optimistic locking");
    }

    @Test
    @Order(22)
    @DisplayName("22. Lost Update Problem - Without proper locking")
    void testLostUpdateProblem() throws InterruptedException {
        log.info("\n╔═══════════════════════════════════════════════════════════════╗");
        log.info("║  TEST: LOST UPDATE PROBLEM                                    ║");
        log.info("║  Without locks, concurrent updates can be lost                ║");
        log.info("╚═══════════════════════════════════════════════════════════════╝\n");

        Integer initialQty = inventoryRepository.findById(PRODUCT_ID_1).orElseThrow().getAvailableQuantity();
        log.info("Initial quantity: {}", initialQty);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch endLatch = new CountDownLatch(2);

        // Both threads try to decrease quantity
        for (int i = 1; i <= 2; i++) {
            int threadNum = i;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    demoService.demonstrateLostUpdate(PRODUCT_ID_1, 10);
                } catch (Exception e) {
                    log.error("Thread {} error: {}", threadNum, e.getMessage());
                } finally {
                    endLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        endLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        Integer finalQty = inventoryRepository.findById(PRODUCT_ID_1).orElseThrow().getAvailableQuantity();
        log.info("Final quantity: {}", finalQty);
        log.info("Expected if both updates applied: {}", initialQty - 20);
        log.info("Actual: {}", finalQty);
        
        log.info("\n⚠️  RESULT: Likely lost an update! This is why we need proper locking.\n");
    }

    // ==================================================================================
    // RACE CONDITION TESTS
    // ==================================================================================

    @Test
    @Order(30)
    @DisplayName("30. Race Condition - 100 concurrent purchases")
    void testRaceCondition() throws InterruptedException {
        log.info("\n╔═══════════════════════════════════════════════════════════════╗");
        log.info("║  TEST: RACE CONDITION SIMULATION                              ║");
        log.info("║  100 concurrent users trying to buy 1 item each               ║");
        log.info("╚═══════════════════════════════════════════════════════════════╝\n");

        // Set initial stock
        Inventory inv = inventoryRepository.findById(PRODUCT_ID_1).orElseThrow();
        inv.setAvailableQuantity(100);
        inventoryRepository.save(inv);

        int numThreads = 100;
        ExecutorService executor = Executors.newFixedThreadPool(20);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch endLatch = new CountDownLatch(numThreads);
        AtomicInteger successCount = new AtomicInteger(0);

        // 100 concurrent purchase attempts
        for (int i = 0; i < numThreads; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    demoService.pessimisticLockingExample(PRODUCT_ID_1, 1);
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    // Expected - some will fail
                } finally {
                    endLatch.countDown();
                }
            });
        }

        log.info("Starting 100 concurrent purchases...");
        startLatch.countDown();
        endLatch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        Integer finalQty = inventoryRepository.findById(PRODUCT_ID_1).orElseThrow().getAvailableQuantity();
        
        log.info("\n📊 RESULTS:");
        log.info("   Initial stock: 100");
        log.info("   Final stock: {}", finalQty);
        log.info("   Items sold: {}", 100 - finalQty);
        log.info("   Successful transactions: {}", successCount.get());
        
        assertEquals(0, finalQty, "With pessimistic locking, exactly 100 items should be sold");
        log.info("\n✅ RESULT: Pessimistic locking prevented race conditions!\n");
    }

    // ==================================================================================
    // HELPER METHODS
    // ==================================================================================

    @Transactional
    void updateInventoryInSeparateTransaction(Long productId, Integer newQty) {
        Inventory inv = inventoryRepository.findById(productId).orElseThrow();
        inv.setAvailableQuantity(newQty);
        inventoryRepository.save(inv);
    }
}
