package com.vv456.Inventory_service.controller;

import com.vv456.Inventory_service.dto.CheckAndReserveRequest;
import com.vv456.Inventory_service.dto.CheckAndReserveResponse;
import com.vv456.Inventory_service.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
@Tag(name = "Inventory", description = "Inventory management APIs for stock checking and reservation")
@SecurityRequirement(name = "Bearer Authentication")
public class InventoryController {

    private final InventoryService inventoryService;

    @Operation(
            summary = "Check and reserve inventory",
            description = "Checks product availability and reserves the specified quantity if available"
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Inventory checked and reserved successfully",
                    content = @Content(schema = @Schema(implementation = CheckAndReserveResponse.class))
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "Insufficient inventory or reservation failed",
                    content = @Content(schema = @Schema(implementation = CheckAndReserveResponse.class))
            ),
            @ApiResponse(
                    responseCode = "401",
                    description = "Unauthorized - Invalid or missing JWT token"
            )
    })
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

    @Operation(
            summary = "Release inventory reservation",
            description = "Releases a previously reserved inventory quantity back to available stock"
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Reservation released successfully"
            ),
            @ApiResponse(
                    responseCode = "401",
                    description = "Unauthorized - Invalid or missing JWT token"
            )
    })
    @PostMapping("/release/{productId}/{quantity}")
    public ResponseEntity<String> releaseReservation(
            @Parameter(description = "Product ID", required = true) @PathVariable Long productId,
            @Parameter(description = "Quantity to release", required = true) @PathVariable Integer quantity) {
        inventoryService.releaseReservation(productId, quantity);
        return ResponseEntity.ok("Reservation released successfully");
    }

    @Operation(
            summary = "Confirm inventory reservation",
            description = "Confirms a reservation and deducts the quantity from reserved stock"
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Reservation confirmed successfully"
            ),
            @ApiResponse(
                    responseCode = "401",
                    description = "Unauthorized - Invalid or missing JWT token"
            )
    })
    @PostMapping("/confirm/{productId}/{quantity}")
    public ResponseEntity<String> confirmReservation(
            @Parameter(description = "Product ID", required = true) @PathVariable Long productId,
            @Parameter(description = "Quantity to confirm", required = true) @PathVariable Integer quantity) {
        inventoryService.confirmReservation(productId, quantity);
        return ResponseEntity.ok("Reservation confirmed successfully");
    }
}
