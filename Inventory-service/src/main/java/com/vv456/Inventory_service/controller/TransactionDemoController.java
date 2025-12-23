package com.vv456.Inventory_service.controller;

import com.vv456.Inventory_service.service.TransactionDemoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * REST API endpoints for testing transaction concepts
 * Access these endpoints to trigger different transaction scenarios
 * 
 * Example URLs:
 * - http://localhost:8082/api/transaction-demo/propagation/required?productId=1&quantity=5
 * - http://localhost:8082/api/transaction-demo/locking/pessimistic?productId=1&quantity=10
 */
@RestController
@RequestMapping("/api/transaction-demo")
@RequiredArgsConstructor
@Slf4j
public class TransactionDemoController {

    private final TransactionDemoService demoService;

    // ==================================================================================
    // PROPAGATION ENDPOINTS
    // ==================================================================================

    @PostMapping("/propagation/required")
    public ResponseEntity<Map<String, String>> testPropagationRequired(
            @RequestParam Long productId,
            @RequestParam Integer quantity) {
        log.info("API call: Testing PROPAGATION.REQUIRED");
        demoService.propagationRequired(productId, quantity);
        return success("REQUIRED propagation executed - check logs");
    }

    @PostMapping("/propagation/requires-new")
    public ResponseEntity<Map<String, String>> testPropagationRequiresNew(
            @RequestParam Long productId,
            @RequestParam Integer quantity) {
        log.info("API call: Testing PROPAGATION.REQUIRES_NEW");
        demoService.propagationRequiresNew(productId, quantity);
        return success("REQUIRES_NEW propagation executed - check logs");
    }

    @PostMapping("/propagation/mandatory")
    public ResponseEntity<Map<String, String>> testPropagationMandatory(
            @RequestParam Long productId,
            @RequestParam Integer quantity) {
        log.info("API call: Testing PROPAGATION.MANDATORY");
        try {
            demoService.propagationMandatory(productId, quantity);
            return success("MANDATORY propagation executed");
        } catch (Exception e) {
            return error("Expected! MANDATORY requires existing transaction: " + e.getMessage());
        }
    }

    @GetMapping("/propagation/never")
    public ResponseEntity<Map<String, String>> testPropagationNever(
            @RequestParam Long productId) {
        log.info("API call: Testing PROPAGATION.NEVER");
        Integer quantity = demoService.propagationNever(productId);
        return success("NEVER propagation executed - Quantity: " + quantity);
    }

    // ==================================================================================
    // ISOLATION ENDPOINTS
    // ==================================================================================

    @GetMapping("/isolation/read-uncommitted")
    public ResponseEntity<Map<String, String>> testReadUncommitted(
            @RequestParam Long productId) {
        log.info("API call: Testing ISOLATION.READ_UNCOMMITTED");
        Integer quantity = demoService.readUncommitted(productId);
        return success("READ_UNCOMMITTED - Quantity: " + quantity);
    }

    @GetMapping("/isolation/read-committed")
    public ResponseEntity<Map<String, String>> testReadCommitted(
            @RequestParam Long productId) {
        log.info("API call: Testing ISOLATION.READ_COMMITTED");
        Integer quantity = demoService.readCommitted(productId);
        return success("READ_COMMITTED - Quantity: " + quantity + " (check logs for repeated reads)");
    }

    @GetMapping("/isolation/repeatable-read")
    public ResponseEntity<Map<String, String>> testRepeatableRead(
            @RequestParam Long productId) {
        log.info("API call: Testing ISOLATION.REPEATABLE_READ");
        Integer quantity = demoService.repeatableRead(productId);
        return success("REPEATABLE_READ - Quantity: " + quantity + " (guaranteed same on repeated reads)");
    }

    @GetMapping("/isolation/serializable")
    public ResponseEntity<Map<String, String>> testSerializable(
            @RequestParam Long productId) {
        log.info("API call: Testing ISOLATION.SERIALIZABLE");
        Integer quantity = demoService.serializable(productId);
        return success("SERIALIZABLE - Quantity: " + quantity + " (complete isolation)");
    }

    // ==================================================================================
    // LOCKING ENDPOINTS
    // ==================================================================================

    @PostMapping("/locking/pessimistic")
    public ResponseEntity<Map<String, String>> testPessimisticLocking(
            @RequestParam Long productId,
            @RequestParam Integer quantity) {
        log.info("API call: Testing PESSIMISTIC LOCKING");
        long startTime = System.currentTimeMillis();
        
        demoService.pessimisticLockingExample(productId, quantity);
        
        long duration = System.currentTimeMillis() - startTime;
        return success("Pessimistic lock executed in " + duration + "ms - check logs");
    }

    @PostMapping("/locking/optimistic")
    public ResponseEntity<Map<String, String>> testOptimisticLocking(
            @RequestParam Long productId,
            @RequestParam Integer quantity) {
        log.info("API call: Testing OPTIMISTIC LOCKING");
        
        boolean success = demoService.optimisticLockingExample(productId, quantity);
        
        if (success) {
            return success("Optimistic lock SUCCESS - update applied");
        } else {
            return error("Optimistic lock FAILED - version conflict (someone else updated the row)");
        }
    }

    @PostMapping("/locking/demonstrate-lost-update")
    public ResponseEntity<Map<String, String>> demonstrateLostUpdate(
            @RequestParam Long productId,
            @RequestParam Integer quantity) {
        log.info("API call: Demonstrating LOST UPDATE problem");
        demoService.demonstrateLostUpdate(productId, quantity);
        return success("Lost update demonstration executed - check logs for potential data loss");
    }

    // ==================================================================================
    // ADVANCED SCENARIOS
    // ==================================================================================

    @PostMapping("/scenario/nested-transaction")
    public ResponseEntity<Map<String, String>> testNestedTransaction(
            @RequestParam Long productId,
            @RequestParam Integer quantity) {
        log.info("API call: Testing NESTED TRANSACTIONS");
        demoService.outerTransaction(productId, quantity);
        return success("Nested transaction executed - check logs to see inner/outer behavior");
    }

    // ==================================================================================
    // HELPER METHODS
    // ==================================================================================

    private ResponseEntity<Map<String, String>> success(String message) {
        Map<String, String> response = new HashMap<>();
        response.put("status", "success");
        response.put("message", message);
        return ResponseEntity.ok(response);
    }

    private ResponseEntity<Map<String, String>> error(String message) {
        Map<String, String> response = new HashMap<>();
        response.put("status", "error");
        response.put("message", message);
        return ResponseEntity.badRequest().body(response);
    }

    // ==================================================================================
    // INFO ENDPOINT
    // ==================================================================================

    @GetMapping("/info")
    public ResponseEntity<Map<String, Object>> getInfo() {
        Map<String, Object> info = new HashMap<>();
        info.put("description", "Transaction Concepts Demo API");
        info.put("endpoints", Map.of(
            "Propagation", Map.of(
                "REQUIRED", "POST /propagation/required?productId=1&quantity=5",
                "REQUIRES_NEW", "POST /propagation/requires-new?productId=1&quantity=5",
                "MANDATORY", "POST /propagation/mandatory?productId=1&quantity=5",
                "NEVER", "GET /propagation/never?productId=1"
            ),
            "Isolation", Map.of(
                "READ_UNCOMMITTED", "GET /isolation/read-uncommitted?productId=1",
                "READ_COMMITTED", "GET /isolation/read-committed?productId=1",
                "REPEATABLE_READ", "GET /isolation/repeatable-read?productId=1",
                "SERIALIZABLE", "GET /isolation/serializable?productId=1"
            ),
            "Locking", Map.of(
                "PESSIMISTIC", "POST /locking/pessimistic?productId=1&quantity=10",
                "OPTIMISTIC", "POST /locking/optimistic?productId=1&quantity=10",
                "LOST_UPDATE", "POST /locking/demonstrate-lost-update?productId=1&quantity=10"
            )
        ));
        return ResponseEntity.ok(info);
    }
}
