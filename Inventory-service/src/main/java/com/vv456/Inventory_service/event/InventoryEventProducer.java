package com.vv456.Inventory_service.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryEventProducer {

    private static final String TOPIC_INVENTORY_EVENTS = "inventory-events";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publish(InventoryEvent event) {
        String key = String.valueOf(event.getOrderId());
        CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(TOPIC_INVENTORY_EVENTS, key, event);
        
        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish event {} to topic {}: {}", 
                        event.getClass().getSimpleName(), TOPIC_INVENTORY_EVENTS, ex.getMessage());
            } else if (result != null) {
                log.info("Published {} for orderId {} to partition {} offset {}", 
                        event.getClass().getSimpleName(),
                        event.getOrderId(),
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            }
        });
    }

    public void publishReserved(InventoryReservedEvent event) {
        publish(event);
    }

    public void publishReservationFailed(InventoryReservationFailedEvent event) {
        publish(event);
    }

    public void publishReleased(InventoryReleasedEvent event) {
        publish(event);
    }

    public void publishConfirmed(InventoryConfirmedEvent event) {
        publish(event);
    }

    public void publishLowStockAlert(LowStockAlertEvent event) {
        String key = String.valueOf(event.getProductId());
        CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(TOPIC_INVENTORY_EVENTS, key, event);
        
        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish LowStockAlert for product {}: {}", 
                        event.getProductId(), ex.getMessage());
            } else if (result != null) {
                log.warn("LOW STOCK ALERT: Product {} ({}) has only {} units (threshold: {})", 
                        event.getProductId(),
                        event.getProductName(),
                        event.getCurrentStock(),
                        event.getThreshold());
            }
        });
    }
}
