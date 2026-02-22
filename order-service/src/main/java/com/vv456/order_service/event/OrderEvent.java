package com.vv456.order_service.event;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Base type for order lifecycle events published to Kafka.
 * Enables polymorphic deserialization for the consumer.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = OrderPlacedEvent.class, name = "ORDER_PLACED"),
        @JsonSubTypes.Type(value = OrderConfirmedEvent.class, name = "ORDER_CONFIRMED"),
        @JsonSubTypes.Type(value = OrderCancelledEvent.class, name = "ORDER_CANCELLED"),
        @JsonSubTypes.Type(value = OrderShippedEvent.class, name = "ORDER_SHIPPED")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public abstract class OrderEvent {

    private Long orderId;
    private Long userId;
    private BigDecimal totalAmount;
    private Instant timestamp;

    public OrderEvent(Long orderId, Long userId, BigDecimal totalAmount) {
        this.orderId = orderId;
        this.userId = userId;
        this.totalAmount = totalAmount;
        this.timestamp = Instant.now();
    }
}
