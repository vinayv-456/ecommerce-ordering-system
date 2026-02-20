package com.vv456.order_service.event;

import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * Consumes order events from Kafka for logging/observability.
 * Demonstrates: consumer, partitions, consumer groups.
 */
@Slf4j
@Component
public class OrderEventListener {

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
}
