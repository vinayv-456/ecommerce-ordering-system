package com.vv456.order_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class OrderPlacedEvent extends OrderEvent {

    public OrderPlacedEvent(Long orderId, Long userId, BigDecimal totalAmount) {
        super(orderId, userId, totalAmount);
    }
}
