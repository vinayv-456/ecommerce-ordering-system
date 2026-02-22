package com.vv456.Inventory_service.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vv456.Inventory_service.service.InventoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.DltStrategy;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryEventListener {

    private final InventoryService inventoryService;
    private final ObjectMapper objectMapper;

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2.0, maxDelay = 10000),
            dltStrategy = DltStrategy.FAIL_ON_ERROR,
            topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
            include = {Exception.class}
    )
    @KafkaListener(
            topics = "order-events",
            groupId = "inventory-order-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void handleOrderEvent(ConsumerRecord<String, Object> record) {
        OrderEventData event = objectMapper.convertValue(record.value(), OrderEventData.class);
        log.info("Received order event: type={}, orderId={}, partition={}, offset={}",
                event.getType(), event.getOrderId(), record.partition(), record.offset());

        try {
            switch (event.getType()) {
                case "ORDER_PLACED" -> handleOrderPlaced(event);
                case "ORDER_CANCELLED" -> handleOrderCancelled(event);
                default -> log.debug("Ignoring order event type: {}", event.getType());
            }
        } catch (Exception e) {
            log.error("Error processing order event {}: {}", event.getType(), e.getMessage(), e);
            throw e;
        }
    }

    @KafkaListener(
            topics = "payment-events",
            groupId = "inventory-payment-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void handlePaymentEvent(ConsumerRecord<String, Object> record) {
        PaymentEventData event = objectMapper.convertValue(record.value(), PaymentEventData.class);
        log.info("Received payment event: type={}, orderId={}, partition={}, offset={}",
                event.getType(), event.getOrderId(), record.partition(), record.offset());

        try {
            switch (event.getType()) {
                case "PAYMENT_SUCCEEDED" -> handlePaymentSucceeded(event);
                case "PAYMENT_FAILED" -> handlePaymentFailed(event);
                default -> log.debug("Ignoring payment event type: {}", event.getType());
            }
        } catch (Exception e) {
            log.error("Error processing payment event {}: {}", event.getType(), e.getMessage(), e);
            throw e;
        }
    }

    private void handleOrderPlaced(OrderEventData event) {
        log.info("Processing ORDER_PLACED for orderId: {}, userId: {}, items: {}",
                event.getOrderId(), event.getUserId(), 
                event.getItems() != null ? event.getItems().size() : 0);

        if (event.getItems() == null || event.getItems().isEmpty()) {
            log.warn("ORDER_PLACED event has no items, skipping reservation for orderId: {}", event.getOrderId());
            return;
        }

        inventoryService.handleOrderPlacedEvent(event);
    }

    private void handleOrderCancelled(OrderEventData event) {
        log.info("Processing ORDER_CANCELLED for orderId: {}, reason: {}",
                event.getOrderId(), event.getReason());

        inventoryService.handleOrderCancelledEvent(event);
    }

    private void handlePaymentSucceeded(PaymentEventData event) {
        log.info("Processing PAYMENT_SUCCEEDED for orderId: {}, paymentId: {}",
                event.getOrderId(), event.getPaymentId());

        inventoryService.handlePaymentSucceededEvent(event);
    }

    private void handlePaymentFailed(PaymentEventData event) {
        log.info("Processing PAYMENT_FAILED for orderId: {}, reason: {}",
                event.getOrderId(), event.getReason());

        inventoryService.handlePaymentFailedEvent(event);
    }

    @org.springframework.kafka.annotation.DltHandler
    public void handleDlt(ConsumerRecord<String, ?> record) {
        log.error("DLT Handler: Failed to process message after retries. Topic: {}, Partition: {}, Offset: {}, Key: {}",
                record.topic(), record.partition(), record.offset(), record.key());
    }
}
