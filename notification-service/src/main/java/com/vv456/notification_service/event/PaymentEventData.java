package com.vv456.notification_service.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class PaymentEventData {

    private String type;
    private Long orderId;
    private Long paymentId;
    private Long userId;
    private BigDecimal amount;
    private String transactionId;
    private String paymentMethod;
    private String reason;
    private Long refundId;
    private Instant timestamp;
}
