package com.vv456.order_service.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class InventoryEventData {

    private String type;
    private Long orderId;
    private Long userId;
    private Long reservationId;
    private BigDecimal totalAmount;
    private String paymentMethod;
    private String reason;
    private List<ItemData> items;
    private List<FailedItemData> failedItems;
    private Instant timestamp;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ItemData {
        private Long productId;
        private Integer quantity;
        private Integer availableAfterReservation;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FailedItemData {
        private Long productId;
        private Integer requestedQuantity;
        private Integer availableQuantity;
        private String reason;
    }
}
