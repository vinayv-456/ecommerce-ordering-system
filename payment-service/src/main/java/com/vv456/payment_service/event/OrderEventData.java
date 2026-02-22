package com.vv456.payment_service.event;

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
public class OrderEventData {

    private String type;
    private Long orderId;
    private Long userId;
    private BigDecimal totalAmount;
    private String reason;
    private Long paymentId;
    private Instant timestamp;
}
