package com.vv456.Inventory_service.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryItemEventData {
    private Long productId;
    private Integer quantity;
    private Integer availableAfterReservation;
}
