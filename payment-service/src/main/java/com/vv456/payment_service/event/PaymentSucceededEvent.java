package com.vv456.payment_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class PaymentSucceededEvent extends PaymentEvent {

    private String transactionId;
    private String paymentMethod;

    public PaymentSucceededEvent(Long orderId, Long paymentId, Long userId, 
                                  BigDecimal amount, String transactionId, String paymentMethod) {
        super(orderId, paymentId, userId, amount);
        this.transactionId = transactionId;
        this.paymentMethod = paymentMethod;
    }
}
