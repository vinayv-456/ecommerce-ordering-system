package com.vv456.notification_service.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vv456.notification_service.service.NotificationService;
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
public class NotificationEventListener {

    private final NotificationService notificationService;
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
            groupId = "notification-order-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void handleOrderEvent(ConsumerRecord<String, Object> record) {
        OrderEventData event = objectMapper.convertValue(record.value(), OrderEventData.class);
        log.info("[Notification] Received order event: type={}, orderId={}, partition={}, offset={}",
                event.getType(), event.getOrderId(), record.partition(), record.offset());

        try {
            switch (event.getType()) {
                case "ORDER_CONFIRMED" -> handleOrderConfirmed(event);
                case "ORDER_CANCELLED" -> handleOrderCancelled(event);
                case "ORDER_SHIPPED" -> handleOrderShipped(event);
                default -> log.debug("Ignoring order event type: {}", event.getType());
            }
        } catch (Exception e) {
            log.error("Error processing order event {}: {}", event.getType(), e.getMessage(), e);
            throw e;
        }
    }

    @KafkaListener(
            topics = "payment-events",
            groupId = "notification-payment-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void handlePaymentEvent(ConsumerRecord<String, Object> record) {
        PaymentEventData event = objectMapper.convertValue(record.value(), PaymentEventData.class);
        log.info("[Notification] Received payment event: type={}, orderId={}, partition={}, offset={}",
                event.getType(), event.getOrderId(), record.partition(), record.offset());

        try {
            switch (event.getType()) {
                case "PAYMENT_FAILED" -> handlePaymentFailed(event);
                case "REFUND_COMPLETED" -> handleRefundCompleted(event);
                default -> log.debug("Ignoring payment event type: {}", event.getType());
            }
        } catch (Exception e) {
            log.error("Error processing payment event {}: {}", event.getType(), e.getMessage(), e);
            throw e;
        }
    }

    @KafkaListener(
            topics = "inventory-events",
            groupId = "notification-inventory-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void handleInventoryEvent(ConsumerRecord<String, Object> record) {
        InventoryEventData event = objectMapper.convertValue(record.value(), InventoryEventData.class);
        log.info("[Notification] Received inventory event: type={}, productId={}, partition={}, offset={}",
                event.getType(), event.getProductId(), record.partition(), record.offset());

        try {
            if ("LOW_STOCK_ALERT".equals(event.getType())) {
                handleLowStockAlert(event);
            } else {
                log.debug("Ignoring inventory event type: {}", event.getType());
            }
        } catch (Exception e) {
            log.error("Error processing inventory event {}: {}", event.getType(), e.getMessage(), e);
            throw e;
        }
    }

    private void handleOrderConfirmed(OrderEventData event) {
        log.info("[Notification] Processing ORDER_CONFIRMED for orderId: {}", event.getOrderId());
        notificationService.sendOrderConfirmationEmail(
                event.getUserId(), 
                event.getOrderId(), 
                event.getTotalAmount());
        
        notificationService.sendPushNotification(
                event.getUserId(),
                "Order Confirmed! 🎉",
                "Your order #" + event.getOrderId() + " has been confirmed.");
    }

    private void handleOrderCancelled(OrderEventData event) {
        log.info("[Notification] Processing ORDER_CANCELLED for orderId: {}", event.getOrderId());
        notificationService.sendOrderCancellationEmail(
                event.getUserId(), 
                event.getOrderId(), 
                event.getReason());
    }

    private void handleOrderShipped(OrderEventData event) {
        log.info("[Notification] Processing ORDER_SHIPPED for orderId: {}", event.getOrderId());
        notificationService.sendShippingNotification(
                event.getUserId(),
                event.getOrderId(),
                event.getTrackingNumber(),
                event.getCarrier());
        
        notificationService.sendSmsNotification(
                event.getUserId(),
                "Your order #" + event.getOrderId() + " has shipped! Track: " + event.getTrackingNumber());
    }

    private void handlePaymentFailed(PaymentEventData event) {
        log.info("[Notification] Processing PAYMENT_FAILED for orderId: {}", event.getOrderId());
        notificationService.sendPaymentFailedNotification(
                event.getUserId(),
                event.getOrderId(),
                event.getReason());
    }

    private void handleRefundCompleted(PaymentEventData event) {
        log.info("[Notification] Processing REFUND_COMPLETED for orderId: {}", event.getOrderId());
        notificationService.sendRefundNotification(
                event.getUserId(),
                event.getOrderId(),
                event.getAmount());
    }

    private void handleLowStockAlert(InventoryEventData event) {
        log.info("[Notification] Processing LOW_STOCK_ALERT for productId: {}", event.getProductId());
        notificationService.sendLowStockAlert(
                event.getProductId(),
                event.getProductName(),
                event.getCurrentStock(),
                event.getThreshold());
    }

    @org.springframework.kafka.annotation.DltHandler
    public void handleDlt(ConsumerRecord<String, ?> record) {
        log.error("[Notification-DLT] Failed to process message after retries. Topic: {}, Partition: {}, Offset: {}, Key: {}",
                record.topic(), record.partition(), record.offset(), record.key());
    }
}
