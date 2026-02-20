package com.vv456.order_service.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

/**
 * Publishes order lifecycle events to Kafka topic "order-events".
 * Uses userId as the message key so events for the same user go to the same partition
 * (preserves ordering per user).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventProducer {

    public static final String TOPIC_ORDER_EVENTS = "order-events";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publish(OrderEvent event) {
        String key = String.valueOf(event.getUserId());
        CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(TOPIC_ORDER_EVENTS, key, event);
        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish event {} to topic {}: {}", event, TOPIC_ORDER_EVENTS, ex.getMessage());
            } else if (result != null) {
                log.debug("Published event {} to partition {} offset {}", 
                        event.getClass().getSimpleName(),
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            }
        });
    }
}
