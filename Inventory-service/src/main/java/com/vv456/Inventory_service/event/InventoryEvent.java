package com.vv456.Inventory_service.event;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = InventoryReservedEvent.class, name = "INVENTORY_RESERVED"),
        @JsonSubTypes.Type(value = InventoryReservationFailedEvent.class, name = "INVENTORY_RESERVATION_FAILED"),
        @JsonSubTypes.Type(value = InventoryReleasedEvent.class, name = "INVENTORY_RELEASED"),
        @JsonSubTypes.Type(value = InventoryConfirmedEvent.class, name = "INVENTORY_CONFIRMED"),
        @JsonSubTypes.Type(value = LowStockAlertEvent.class, name = "LOW_STOCK_ALERT")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public abstract class InventoryEvent {

    private Long orderId;
    private Instant timestamp;

    public InventoryEvent(Long orderId) {
        this.orderId = orderId;
        this.timestamp = Instant.now();
    }
}
