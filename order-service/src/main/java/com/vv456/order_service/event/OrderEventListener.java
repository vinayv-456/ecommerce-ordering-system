package com.vv456.order_service.event;

import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

/**
 * Consumes order events from Kafka for logging/observability.
 * Demonstrates: consumer, partitions, consumer groups, manual acknowledgment, retry, DLT.
 */
@Slf4j
@Component
public class OrderEventListener {

    public static final String TOPIC_ORDER_EVENTS_DLT = "order-events-dlt";

    /**
     * Auto-acknowledge listener (default behavior).
     * Offset is committed automatically after the method returns successfully.
     */
    @KafkaListener(
            topics = OrderEventProducer.TOPIC_ORDER_EVENTS,
            groupId = "order-events-logger"
    )
    public void handleOrderEvent(
            OrderEvent event,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset
    ) {
        log.info("[Kafka] Received {} | orderId={} userId={} amount={} | partition={} offset={}",
                event.getClass().getSimpleName(),
                event.getOrderId(),
                event.getUserId(),
                event.getTotalAmount(),
                partition,
                offset);
    }

    /**
     * Manual acknowledgment listener (for learning purposes).
     * Offset is only committed when acknowledge() is explicitly called.
     * Uses a separate consumer group to receive all messages independently.
     */
    @KafkaListener(
            topics = OrderEventProducer.TOPIC_ORDER_EVENTS,
            groupId = "order-events-manual-ack",
            containerFactory = "manualAckListenerContainerFactory"
    )
    public void handleOrderEventWithManualAck(
            OrderEvent event,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment acknowledgment
    ) {
        try {
            log.info("[Kafka-ManualAck] Processing {} | orderId={} | partition={} offset={}",
                    event.getClass().getSimpleName(),
                    event.getOrderId(),
                    partition,
                    offset);

            // Simulate processing - only acknowledge after successful processing
            // If an exception occurs before this line, the message won't be acknowledged
            // and will be redelivered on restart

            acknowledgment.acknowledge();
            log.debug("[Kafka-ManualAck] Acknowledged offset {} on partition {}", offset, partition);

        } catch (Exception e) {
            log.error("[Kafka-ManualAck] Failed to process event, NOT acknowledging: {}", e.getMessage());
            // Message will be redelivered on next poll or restart
        }
    }

    /**
     * Retryable listener with Dead Letter Topic (DLT) handling.
     * If processing fails after all retries, the message goes to the DLT.
     * Uses a separate consumer group to receive all messages independently.
     */
    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2.0, maxDelay = 10000),
            dltTopicSuffix = "-dlt",
            topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
            include = {RuntimeException.class}
    )
    @KafkaListener(
            topics = OrderEventProducer.TOPIC_ORDER_EVENTS,
            groupId = "order-events-retry-dlt"
    )
    public void handleOrderEventWithRetry(
            OrderEvent event,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset
    ) {
        log.info("[Kafka-Retry] Processing {} | orderId={} | partition={} offset={}",
                event.getClass().getSimpleName(),
                event.getOrderId(),
                partition,
                offset);

        // Uncomment to simulate failures for testing DLT:
        // if (event.getOrderId() % 5 == 0) {
        //     throw new RuntimeException("Simulated failure for orderId=" + event.getOrderId());
        // }
    }

    /**
     * Dead Letter Topic handler - receives messages that failed all retry attempts.
     */
    @DltHandler
    public void handleDlt(
            OrderEvent event,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            @Header(KafkaHeaders.EXCEPTION_MESSAGE) String exceptionMessage
    ) {
        log.error("[Kafka-DLT] Message sent to DLT | {} | orderId={} | partition={} offset={} | reason={}",
                event.getClass().getSimpleName(),
                event.getOrderId(),
                partition,
                offset,
                exceptionMessage);

        // In production, you might:
        // - Store in a database for manual review
        // - Send an alert to operations team
        // - Attempt alternative processing
    }
}
