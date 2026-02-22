package com.vv456.payment_service.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class RefundCompletedEvent extends PaymentEvent {

    private Long refundId;
    private String reason;

    public RefundCompletedEvent(Long orderId, Long paymentId, Long userId,
                                 BigDecimal amount, Long refundId, String reason) {
        super(orderId, paymentId, userId, amount);
        this.refundId = refundId;
        this.reason = reason;
    }
}
