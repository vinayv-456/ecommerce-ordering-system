package com.vv456.Inventory_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class InventoryReleasedEvent extends InventoryEvent {

    private String reason;
    private List<InventoryItemEventData> items;

    public InventoryReleasedEvent(Long orderId, String reason, List<InventoryItemEventData> items) {
        super(orderId);
        this.reason = reason;
        this.items = items;
    }
}
