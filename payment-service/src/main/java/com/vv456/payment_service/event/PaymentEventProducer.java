package com.vv456.payment_service.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventProducer {

    private static final String TOPIC_PAYMENT_EVENTS = "payment-events";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publish(PaymentEvent event) {
        String key = String.valueOf(event.getOrderId());
        CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(TOPIC_PAYMENT_EVENTS, key, event);
        
        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish event {} to topic {}: {}", 
                        event.getClass().getSimpleName(), TOPIC_PAYMENT_EVENTS, ex.getMessage());
            } else if (result != null) {
                log.info("Published {} for orderId {} to partition {} offset {}", 
                        event.getClass().getSimpleName(),
                        event.getOrderId(),
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            }
        });
    }

    public void publishPaymentSucceeded(PaymentSucceededEvent event) {
        log.info("Publishing PAYMENT_SUCCEEDED for orderId: {}, paymentId: {}", 
                event.getOrderId(), event.getPaymentId());
        publish(event);
    }

    public void publishPaymentFailed(PaymentFailedEvent event) {
        log.info("Publishing PAYMENT_FAILED for orderId: {}, reason: {}", 
                event.getOrderId(), event.getReason());
        publish(event);
    }

    public void publishRefundCompleted(RefundCompletedEvent event) {
        log.info("Publishing REFUND_COMPLETED for orderId: {}, refundId: {}", 
                event.getOrderId(), event.getRefundId());
        publish(event);
    }
}
