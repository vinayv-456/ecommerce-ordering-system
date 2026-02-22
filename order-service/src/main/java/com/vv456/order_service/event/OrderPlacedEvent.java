package com.vv456.order_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class OrderPlacedEvent extends OrderEvent {

    private List<OrderItemEventData> items;
    private String paymentMethod;

    public OrderPlacedEvent(Long orderId, Long userId, BigDecimal totalAmount) {
        super(orderId, userId, totalAmount);
    }

    public OrderPlacedEvent(Long orderId, Long userId, BigDecimal totalAmount, 
                            List<OrderItemEventData> items, String paymentMethod) {
        super(orderId, userId, totalAmount);
        this.items = items;
        this.paymentMethod = paymentMethod;
    }
}
