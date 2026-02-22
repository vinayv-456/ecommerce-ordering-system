package com.vv456.notification_service.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Slf4j
@Service
public class NotificationService {

    public void sendOrderConfirmationEmail(Long userId, Long orderId, BigDecimal totalAmount) {
        log.info("📧 [EMAIL] Sending order confirmation to user {}", userId);
        log.info("   Subject: Your order #{} has been confirmed!", orderId);
        log.info("   Body: Thank you for your order. Total amount: ${}", totalAmount);
        log.info("   [MOCK] Email sent successfully to user {}", userId);
    }

    public void sendOrderCancellationEmail(Long userId, Long orderId, String reason) {
        log.info("📧 [EMAIL] Sending order cancellation to user {}", userId);
        log.info("   Subject: Your order #{} has been cancelled", orderId);
        log.info("   Body: We're sorry, your order has been cancelled. Reason: {}", reason);
        log.info("   [MOCK] Email sent successfully to user {}", userId);
    }

    public void sendPaymentFailedNotification(Long userId, Long orderId, String reason) {
        log.info("📧 [EMAIL] Sending payment failed notification to user {}", userId);
        log.info("   Subject: Payment failed for order #{}", orderId);
        log.info("   Body: Unfortunately, your payment could not be processed. Reason: {}", reason);
        log.info("   [MOCK] Email sent successfully to user {}", userId);
    }

    public void sendShippingNotification(Long userId, Long orderId, String trackingNumber, String carrier) {
        log.info("📧 [EMAIL] Sending shipping notification to user {}", userId);
        log.info("   Subject: Your order #{} has shipped!", orderId);
        log.info("   Body: Your order is on its way! Carrier: {}, Tracking: {}", carrier, trackingNumber);
        log.info("   [MOCK] Email sent successfully to user {}", userId);
    }

    public void sendRefundNotification(Long userId, Long orderId, BigDecimal amount) {
        log.info("📧 [EMAIL] Sending refund notification to user {}", userId);
        log.info("   Subject: Refund processed for order #{}", orderId);
        log.info("   Body: Your refund of ${} has been processed.", amount);
        log.info("   [MOCK] Email sent successfully to user {}", userId);
    }

    public void sendLowStockAlert(Long productId, String productName, Integer currentStock, Integer threshold) {
        log.warn("🚨 [ADMIN ALERT] Low stock alert!");
        log.warn("   Product: {} (ID: {})", productName, productId);
        log.warn("   Current Stock: {} (Threshold: {})", currentStock, threshold);
        log.warn("   [MOCK] Admin notification sent");
    }

    public void sendSmsNotification(Long userId, String message) {
        log.info("📱 [SMS] Sending SMS to user {}", userId);
        log.info("   Message: {}", message);
        log.info("   [MOCK] SMS sent successfully");
    }

    public void sendPushNotification(Long userId, String title, String body) {
        log.info("🔔 [PUSH] Sending push notification to user {}", userId);
        log.info("   Title: {}", title);
        log.info("   Body: {}", body);
        log.info("   [MOCK] Push notification sent successfully");
    }
}
