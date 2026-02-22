package com.vv456.payment_service.event;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = PaymentSucceededEvent.class, name = "PAYMENT_SUCCEEDED"),
        @JsonSubTypes.Type(value = PaymentFailedEvent.class, name = "PAYMENT_FAILED"),
        @JsonSubTypes.Type(value = RefundCompletedEvent.class, name = "REFUND_COMPLETED")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public abstract class PaymentEvent {

    private Long orderId;
    private Long paymentId;
    private Long userId;
    private BigDecimal amount;
    private Instant timestamp;

    public PaymentEvent(Long orderId, Long paymentId, Long userId, BigDecimal amount) {
        this.orderId = orderId;
        this.paymentId = paymentId;
        this.userId = userId;
        this.amount = amount;
        this.timestamp = Instant.now();
    }
}
