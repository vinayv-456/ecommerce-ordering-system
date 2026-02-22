package com.vv456.payment_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class PaymentFailedEvent extends PaymentEvent {

    private String reason;
    private String paymentMethod;

    public PaymentFailedEvent(Long orderId, Long paymentId, Long userId, 
                               BigDecimal amount, String reason, String paymentMethod) {
        super(orderId, paymentId, userId, amount);
        this.reason = reason;
        this.paymentMethod = paymentMethod;
    }
}
