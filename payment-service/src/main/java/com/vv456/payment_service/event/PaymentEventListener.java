package com.vv456.payment_service.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vv456.payment_service.service.PaymentService;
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
public class PaymentEventListener {

    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2.0, maxDelay = 10000),
            dltStrategy = DltStrategy.FAIL_ON_ERROR,
            topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
            include = {Exception.class}
    )
    @KafkaListener(
            topics = "inventory-events",
            groupId = "payment-inventory-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void handleInventoryEvent(ConsumerRecord<String, Object> record) {
        InventoryEventData event = objectMapper.convertValue(record.value(), InventoryEventData.class);
        log.info("Received inventory event: type={}, orderId={}, partition={}, offset={}",
                event.getType(), event.getOrderId(), record.partition(), record.offset());

        try {
            switch (event.getType()) {
                case "INVENTORY_RESERVED" -> handleInventoryReserved(event);
                case "INVENTORY_RESERVATION_FAILED" -> handleInventoryReservationFailed(event);
                default -> log.debug("Ignoring inventory event type: {}", event.getType());
            }
        } catch (Exception e) {
            log.error("Error processing inventory event {}: {}", event.getType(), e.getMessage(), e);
            throw e;
        }
    }

    @KafkaListener(
            topics = "order-events",
            groupId = "payment-order-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void handleOrderEvent(ConsumerRecord<String, Object> record) {
        OrderEventData event = objectMapper.convertValue(record.value(), OrderEventData.class);
        log.info("Received order event: type={}, orderId={}, partition={}, offset={}",
                event.getType(), event.getOrderId(), record.partition(), record.offset());

        try {
            if ("ORDER_CANCELLED".equals(event.getType())) {
                handleOrderCancelled(event);
            } else {
                log.debug("Ignoring order event type: {}", event.getType());
            }
        } catch (Exception e) {
            log.error("Error processing order event {}: {}", event.getType(), e.getMessage(), e);
            throw e;
        }
    }

    private void handleInventoryReserved(InventoryEventData event) {
        log.info("Processing INVENTORY_RESERVED for orderId: {}, paymentMethod: {}",
                event.getOrderId(), event.getPaymentMethod());

        if (event.getPaymentMethod() == null) {
            log.warn("No payment method specified for orderId: {}, skipping payment processing", event.getOrderId());
            return;
        }

        paymentService.processPaymentFromEvent(event);
    }

    private void handleInventoryReservationFailed(InventoryEventData event) {
        log.info("Processing INVENTORY_RESERVATION_FAILED for orderId: {}", event.getOrderId());
        // No payment to process since inventory failed
    }

    private void handleOrderCancelled(OrderEventData event) {
        log.info("Processing ORDER_CANCELLED for orderId: {}, checking for refund", event.getOrderId());
        
        if (event.getPaymentId() != null) {
            paymentService.processRefundFromEvent(event);
        } else {
            log.info("No paymentId in ORDER_CANCELLED event for orderId: {}, no refund needed", event.getOrderId());
        }
    }

    @org.springframework.kafka.annotation.DltHandler
    public void handleDlt(ConsumerRecord<String, ?> record) {
        log.error("DLT Handler: Failed to process message after retries. Topic: {}, Partition: {}, Offset: {}, Key: {}",
                record.topic(), record.partition(), record.offset(), record.key());
    }
}
