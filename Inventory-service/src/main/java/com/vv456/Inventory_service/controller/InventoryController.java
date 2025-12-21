package com.vv456.Inventory_service.controller;

import com.vv456.Inventory_service.dto.CheckAndReserveRequest;
import com.vv456.Inventory_service.dto.CheckAndReserveResponse;
import com.vv456.Inventory_service.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;

    @PostMapping("/check-and-reserve")
    public ResponseEntity<CheckAndReserveResponse> checkAndReserve(
            @RequestBody CheckAndReserveRequest request) {
        CheckAndReserveResponse response = inventoryService.checkAndReserve(request);
        
        if (response.isSuccess()) {
            return ResponseEntity.ok(response);
        } else {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
        }
    }

    @PostMapping("/release/{productId}/{quantity}")
    public ResponseEntity<String> releaseReservation(
            @PathVariable Long productId,
            @PathVariable Integer quantity) {
        inventoryService.releaseReservation(productId, quantity);
        return ResponseEntity.ok("Reservation released successfully");
    }

    @PostMapping("/confirm/{productId}/{quantity}")
    public ResponseEntity<String> confirmReservation(
            @PathVariable Long productId,
            @PathVariable Integer quantity) {
        inventoryService.confirmReservation(productId, quantity);
        return ResponseEntity.ok("Reservation confirmed successfully");
    }
}
