package com.vv456.Inventory_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class InventoryConfirmedEvent extends InventoryEvent {

    private List<InventoryItemEventData> items;

    public InventoryConfirmedEvent(Long orderId, List<InventoryItemEventData> items) {
        super(orderId);
        this.items = items;
    }
}
