package com.vv456.order_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class OrderShippedEvent extends OrderEvent {

    private String trackingNumber;
    private String carrier;

    public OrderShippedEvent(Long orderId, Long userId, BigDecimal totalAmount, 
                             String trackingNumber, String carrier) {
        super(orderId, userId, totalAmount);
        this.trackingNumber = trackingNumber;
        this.carrier = carrier;
    }
}
