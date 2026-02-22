package com.vv456.Inventory_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class InventoryReservationFailedEvent extends InventoryEvent {

    private Long userId;
    private String reason;
    private List<FailedItem> failedItems;

    public InventoryReservationFailedEvent(Long orderId, Long userId, String reason, List<FailedItem> failedItems) {
        super(orderId);
        this.userId = userId;
        this.reason = reason;
        this.failedItems = failedItems;
    }

    @Data
    @NoArgsConstructor
    public static class FailedItem {
        private Long productId;
        private Integer requestedQuantity;
        private Integer availableQuantity;
        private String reason;

        public FailedItem(Long productId, Integer requestedQuantity, Integer availableQuantity, String reason) {
            this.productId = productId;
            this.requestedQuantity = requestedQuantity;
            this.availableQuantity = availableQuantity;
            this.reason = reason;
        }
    }
}
