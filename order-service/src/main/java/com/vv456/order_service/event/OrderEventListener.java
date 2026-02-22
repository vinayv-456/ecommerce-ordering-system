package com.vv456.order_service.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vv456.order_service.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.DltStrategy;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

/**
 * Consumes order events from Kafka for logging/observability.
 * Also consumes inventory and payment events for saga orchestration.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventListener {

    public static final String TOPIC_ORDER_EVENTS_DLT = "order-events-dlt";
    
    private final OrderService orderService;
    private final ObjectMapper objectMapper;

    /**
     * Auto-acknowledge listener (default behavior).
     * Offset is committed automatically after the method returns successfully.
     */
    @KafkaListener(
            topics = OrderEventProducer.TOPIC_ORDER_EVENTS,
            groupId = "order-events-logger"
    )
    public void handleOrderEvent(
            Object rawEvent,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset
    ) {
        OrderEvent event = objectMapper.convertValue(rawEvent, OrderEvent.class);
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
            Object rawEvent,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment acknowledgment
    ) {
        try {
            OrderEvent event = objectMapper.convertValue(rawEvent, OrderEvent.class);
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
            Object rawEvent,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset
    ) {
        OrderEvent event = objectMapper.convertValue(rawEvent, OrderEvent.class);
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
            Object rawEvent,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            @Header(value = KafkaHeaders.EXCEPTION_MESSAGE, required = false) String exceptionMessage
    ) {
        OrderEvent event = objectMapper.convertValue(rawEvent, OrderEvent.class);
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

    // ==================== INVENTORY EVENTS (Saga Choreography) ====================

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2.0, maxDelay = 10000),
            dltStrategy = DltStrategy.FAIL_ON_ERROR,
            topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
            include = {Exception.class}
    )
    @KafkaListener(
            topics = "inventory-events",
            groupId = "order-inventory-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void handleInventoryEvent(ConsumerRecord<String, Object> record) {
        InventoryEventData event = objectMapper.convertValue(record.value(), InventoryEventData.class);
        log.info("[Saga] Received inventory event: type={}, orderId={}, partition={}, offset={}",
                event.getType(), event.getOrderId(), record.partition(), record.offset());

        try {
            switch (event.getType()) {
                case "INVENTORY_RESERVED" -> handleInventoryReserved(event);
                case "INVENTORY_RESERVATION_FAILED" -> handleInventoryReservationFailed(event);
                case "INVENTORY_RELEASED" -> handleInventoryReleased(event);
                case "INVENTORY_CONFIRMED" -> handleInventoryConfirmed(event);
                default -> log.debug("Ignoring inventory event type: {}", event.getType());
            }
        } catch (Exception e) {
            log.error("Error processing inventory event {}: {}", event.getType(), e.getMessage(), e);
            throw e;
        }
    }

    private void handleInventoryReserved(InventoryEventData event) {
        log.info("[Saga] INVENTORY_RESERVED for orderId: {}", event.getOrderId());
        orderService.handleInventoryReserved(event);
    }

    private void handleInventoryReservationFailed(InventoryEventData event) {
        log.info("[Saga] INVENTORY_RESERVATION_FAILED for orderId: {}, reason: {}",
                event.getOrderId(), event.getReason());
        orderService.handleInventoryReservationFailed(event);
    }

    private void handleInventoryReleased(InventoryEventData event) {
        log.info("[Saga] INVENTORY_RELEASED for orderId: {}", event.getOrderId());
    }

    private void handleInventoryConfirmed(InventoryEventData event) {
        log.info("[Saga] INVENTORY_CONFIRMED for orderId: {}", event.getOrderId());
    }

    // ==================== PAYMENT EVENTS (Saga Choreography) ====================

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2.0, maxDelay = 10000),
            dltStrategy = DltStrategy.FAIL_ON_ERROR,
            topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
            include = {Exception.class}
    )
    @KafkaListener(
            topics = "payment-events",
            groupId = "order-payment-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void handlePaymentEvent(ConsumerRecord<String, Object> record) {
        PaymentEventData event = objectMapper.convertValue(record.value(), PaymentEventData.class);
        log.info("[Saga] Received payment event: type={}, orderId={}, partition={}, offset={}",
                event.getType(), event.getOrderId(), record.partition(), record.offset());

        try {
            switch (event.getType()) {
                case "PAYMENT_SUCCEEDED" -> handlePaymentSucceeded(event);
                case "PAYMENT_FAILED" -> handlePaymentFailed(event);
                case "REFUND_COMPLETED" -> handleRefundCompleted(event);
                default -> log.debug("Ignoring payment event type: {}", event.getType());
            }
        } catch (Exception e) {
            log.error("Error processing payment event {}: {}", event.getType(), e.getMessage(), e);
            throw e;
        }
    }

    private void handlePaymentSucceeded(PaymentEventData event) {
        log.info("[Saga] PAYMENT_SUCCEEDED for orderId: {}, paymentId: {}",
                event.getOrderId(), event.getPaymentId());
        orderService.handlePaymentSucceeded(event);
    }

    private void handlePaymentFailed(PaymentEventData event) {
        log.info("[Saga] PAYMENT_FAILED for orderId: {}, reason: {}",
                event.getOrderId(), event.getReason());
        orderService.handlePaymentFailed(event);
    }

    private void handleRefundCompleted(PaymentEventData event) {
        log.info("[Saga] REFUND_COMPLETED for orderId: {}, refundId: {}",
                event.getOrderId(), event.getRefundId());
    }

    @org.springframework.kafka.annotation.DltHandler
    public void handleSagaDlt(ConsumerRecord<String, ?> record) {
        log.error("[Saga-DLT] Failed to process message after retries. Topic: {}, Partition: {}, Offset: {}, Key: {}",
                record.topic(), record.partition(), record.offset(), record.key());
    }
}
