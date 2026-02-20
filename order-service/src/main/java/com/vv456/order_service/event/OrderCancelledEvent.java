package com.vv456.order_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class OrderCancelledEvent extends OrderEvent {

    private String reason;

    public OrderCancelledEvent(Long orderId, Long userId, BigDecimal totalAmount, String reason) {
        super(orderId, userId, totalAmount);
        this.reason = reason;
    }
}
