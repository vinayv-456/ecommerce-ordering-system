package com.vv456.Inventory_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class InventoryReservedEvent extends InventoryEvent {

    private Long userId;
    private Long reservationId;
    private List<InventoryItemEventData> items;
    private BigDecimal totalAmount;
    private String paymentMethod;

    public InventoryReservedEvent(Long orderId, Long userId, Long reservationId, 
                                   List<InventoryItemEventData> items,
                                   BigDecimal totalAmount, String paymentMethod) {
        super(orderId);
        this.userId = userId;
        this.reservationId = reservationId;
        this.items = items;
        this.totalAmount = totalAmount;
        this.paymentMethod = paymentMethod;
    }
}
