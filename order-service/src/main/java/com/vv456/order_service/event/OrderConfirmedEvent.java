package com.vv456.order_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class OrderConfirmedEvent extends OrderEvent {

    private Long paymentId;

    public OrderConfirmedEvent(Long orderId, Long userId, BigDecimal totalAmount, Long paymentId) {
        super(orderId, userId, totalAmount);
        this.paymentId = paymentId;
    }
}
