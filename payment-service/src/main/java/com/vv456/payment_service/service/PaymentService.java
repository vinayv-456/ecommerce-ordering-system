package com.vv456.payment_service.service;

import com.vv456.payment_service.dto.*;
import com.vv456.payment_service.entities.Payment;
import com.vv456.payment_service.entities.Refund;
import com.vv456.payment_service.enums.PaymentStatus;
import com.vv456.payment_service.enums.RefundStatus;
import com.vv456.payment_service.event.*;
import com.vv456.payment_service.exception.InvalidRefundException;
import com.vv456.payment_service.exception.PaymentException;
import com.vv456.payment_service.exception.PaymentNotFoundException;
import com.vv456.payment_service.gateway.PaymentGateway;
import com.vv456.payment_service.gateway.PaymentGatewayResponse;
import com.vv456.payment_service.repository.PaymentRepository;
import com.vv456.payment_service.repository.RefundRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final PaymentGateway paymentGateway;
    private final PaymentEventProducer eventProducer;

    // Critical: Idempotency prevents duplicate charges on retries
    @Transactional
    public PaymentResponse processPayment(PaymentRequest request) {
        log.info("Processing payment for order: {}, idempotency key: {}",
                request.getOrderId(), request.getIdempotencyKey());

        // Check if this exact payment has been processed before (same idempotency key)
        Optional<Payment> existingPayment = paymentRepository.findByOrderIdAndIdempotencyKey(
                request.getOrderId(),
                request.getIdempotencyKey());

        if (existingPayment.isPresent()) {
            log.info("Idempotent request detected for order: {}. Returning existing payment.",
                    request.getOrderId());
            return mapToResponse(existingPayment.get());
        }

        // Check if order already has a successful payment (prevents duplicate from REST
        // + event flows)
        List<Payment> existingByOrder = paymentRepository.findByOrderId(request.getOrderId());
        Optional<Payment> successfulPayment = existingByOrder.stream()
                .filter(p -> p.getStatus() == PaymentStatus.SUCCESS)
                .findFirst();
        if (successfulPayment.isPresent()) {
            log.info("Order {} already has successful payment (id: {}), returning it (avoid duplicate charge).",
                    request.getOrderId(), successfulPayment.get().getId());
            return mapToResponse(successfulPayment.get());
        }

        Payment payment = Payment.builder()
                .orderId(request.getOrderId())
                .idempotencyKey(request.getIdempotencyKey())
                .amount(request.getAmount())
                .currency(request.getCurrency())
                .status(PaymentStatus.PENDING)
                .paymentMethod(request.getPaymentMethod())
                .build();

        // Save immediately to reserve the idempotency key (prevents race conditions)
        payment = paymentRepository.save(payment);
        log.info("Payment record created with id: {} for order: {}",
                payment.getId(), request.getOrderId());

        payment.setStatus(PaymentStatus.PROCESSING);
        payment = paymentRepository.save(payment);

        try {
            PaymentGatewayResponse gatewayResponse = paymentGateway.processPayment(request);

            if (gatewayResponse.isSuccess()) {
                payment.setStatus(PaymentStatus.SUCCESS);
                payment.setGatewayTransactionId(gatewayResponse.getTransactionId());
                payment.setGatewayResponse(gatewayResponse.getRawResponse());
                log.info("Payment successful for order: {}, transaction: {}",
                        request.getOrderId(), gatewayResponse.getTransactionId());
            } else {
                payment.setStatus(PaymentStatus.FAILED);
                payment.setFailureReason(gatewayResponse.getMessage());
                payment.setGatewayResponse(gatewayResponse.getRawResponse());
                log.warn("Payment failed for order: {}, reason: {}",
                        request.getOrderId(), gatewayResponse.getMessage());
            }

        } catch (Exception e) {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("Payment gateway error: " + e.getMessage());
            log.error("Payment gateway error for order: {}", request.getOrderId(), e);
        }

        payment = paymentRepository.save(payment);

        // Publish payment event
        publishPaymentEvent(payment, request.getUserId());

        return mapToResponse(payment);
    }

    private void publishPaymentEvent(Payment payment, Long userId) {
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            eventProducer.publishPaymentSucceeded(new PaymentSucceededEvent(
                    payment.getOrderId(),
                    payment.getId(),
                    userId,
                    payment.getAmount(),
                    payment.getGatewayTransactionId(),
                    payment.getPaymentMethod().name()));
        } else if (payment.getStatus() == PaymentStatus.FAILED) {
            eventProducer.publishPaymentFailed(new PaymentFailedEvent(
                    payment.getOrderId(),
                    payment.getId(),
                    userId,
                    payment.getAmount(),
                    payment.getFailureReason(),
                    payment.getPaymentMethod().name()));
        }
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPaymentById(Long id) {
        log.info("Fetching payment with id: {}", id);
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new PaymentNotFoundException(id));
        return mapToResponse(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentsByOrderId(Long orderId) {
        log.info("Fetching payments for order: {}", orderId);
        List<Payment> payments = paymentRepository.findByOrderId(orderId);
        return payments.stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    // For timeout recovery
    @Transactional(readOnly = true)
    public PaymentResponse getPaymentStatus(Long id) {
        log.info("Checking payment status for id: {}", id);
        return getPaymentById(id);
    }

    @Transactional
    public RefundResponse processRefund(RefundRequest request) {
        log.info("Processing refund for payment: {}", request.getPaymentId());

        Payment payment = paymentRepository.findById(request.getPaymentId())
                .orElseThrow(() -> new PaymentNotFoundException(request.getPaymentId()));

        if (!payment.canBeRefunded()) {
            throw new InvalidRefundException(
                    "Payment cannot be refunded. Current status: " + payment.getStatus());
        }

        // Full refund if amount not specified
        BigDecimal refundAmount = request.getAmount() != null
                ? request.getAmount()
                : payment.getAmount();

        BigDecimal totalRefunded = refundRepository.calculateTotalRefundedAmount(payment.getId());
        if (totalRefunded == null) {
            totalRefunded = BigDecimal.ZERO;
        }

        BigDecimal availableForRefund = payment.getAmount().subtract(totalRefunded);
        if (refundAmount.compareTo(availableForRefund) > 0) {
            throw new InvalidRefundException(
                    String.format("Refund amount %s exceeds available amount %s",
                            refundAmount, availableForRefund));
        }

        Refund refund = Refund.builder()
                .paymentId(payment.getId())
                .amount(refundAmount)
                .reason(request.getReason())
                .status(RefundStatus.PENDING)
                .build();

        refund = refundRepository.save(refund);
        refund.setStatus(RefundStatus.PROCESSING);
        refund = refundRepository.save(refund);

        try {
            PaymentGatewayResponse gatewayResponse = paymentGateway.processRefund(
                    request, payment.getGatewayTransactionId());

            if (gatewayResponse.isSuccess()) {
                refund.setStatus(RefundStatus.SUCCESS);
                refund.setGatewayRefundId(gatewayResponse.getTransactionId());
                log.info("Refund successful for payment: {}, refund id: {}",
                        payment.getId(), refund.getId());

                // Mark payment as REFUNDED if fully refunded
                BigDecimal newTotalRefunded = totalRefunded.add(refundAmount);
                if (newTotalRefunded.compareTo(payment.getAmount()) == 0) {
                    payment.setStatus(PaymentStatus.REFUNDED);
                    paymentRepository.save(payment);
                    log.info("Payment {} fully refunded", payment.getId());
                }

            } else {
                refund.setStatus(RefundStatus.FAILED);
                log.warn("Refund failed for payment: {}, reason: {}",
                        payment.getId(), gatewayResponse.getMessage());
            }

        } catch (Exception e) {
            refund.setStatus(RefundStatus.FAILED);
            log.error("Refund gateway error for payment: {}", payment.getId(), e);
        }

        refund = refundRepository.save(refund);
        return mapToRefundResponse(refund);
    }

    @Transactional(readOnly = true)
    public List<RefundResponse> getRefundsByPaymentId(Long paymentId) {
        log.info("Fetching refunds for payment: {}", paymentId);
        List<Refund> refunds = refundRepository.findByPaymentId(paymentId);
        return refunds.stream()
                .map(this::mapToRefundResponse)
                .collect(Collectors.toList());
    }

    // ==================== EVENT-DRIVEN METHODS ====================

    /**
     * Process payment triggered by INVENTORY_RESERVED event.
     * This is the event-driven entry point for payment processing.
     */
    @Transactional
    public void processPaymentFromEvent(InventoryEventData event) {
        log.info("Processing payment from INVENTORY_RESERVED event for orderId: {}", event.getOrderId());

        // Idempotency: use deterministic key so Kafka retries don't create duplicate
        // payments
        String idempotencyKey = "order-" + event.getOrderId();

        Optional<Payment> existingPayment = paymentRepository.findByOrderIdAndIdempotencyKey(
                event.getOrderId(), idempotencyKey);
        if (existingPayment.isPresent()) {
            log.info("Payment already processed for orderId: {} (idempotency), skipping", event.getOrderId());
            return;
        }

        List<Payment> existingByOrder = paymentRepository.findByOrderId(event.getOrderId());
        if (!existingByOrder.isEmpty()) {
            Payment existing = existingByOrder.get(0);
            if (existing.getStatus() == PaymentStatus.SUCCESS) {
                log.info("Payment already succeeded for orderId: {}, skipping", event.getOrderId());
                return;
            }
            if (existing.getStatus() == PaymentStatus.PROCESSING) {
                log.info("Payment already processing for orderId: {}, skipping", event.getOrderId());
                return;
            }
        }

        // Create payment request from event with deterministic idempotency key
        PaymentRequest request = PaymentRequest.builder()
                .orderId(event.getOrderId())
                .userId(event.getUserId())
                .amount(event.getTotalAmount())
                .paymentMethod(parsePaymentMethod(event.getPaymentMethod()))
                .idempotencyKey(idempotencyKey)
                .currency("USD")
                .build();

        processPayment(request);
    }

    private com.vv456.payment_service.enums.PaymentMethod parsePaymentMethod(String method) {
        if (method == null) {
            return com.vv456.payment_service.enums.PaymentMethod.CREDIT_CARD;
        }
        try {
            return com.vv456.payment_service.enums.PaymentMethod.valueOf(method.toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("Unknown payment method: {}, defaulting to CREDIT_CARD", method);
            return com.vv456.payment_service.enums.PaymentMethod.CREDIT_CARD;
        }
    }

    /**
     * Process refund triggered by ORDER_CANCELLED event.
     * Only processes if payment was successful.
     */
    @Transactional
    public void processRefundFromEvent(OrderEventData event) {
        log.info("Processing refund from ORDER_CANCELLED event for orderId: {}, paymentId: {}",
                event.getOrderId(), event.getPaymentId());

        if (event.getPaymentId() == null) {
            log.info("No paymentId in event, no refund to process");
            return;
        }

        Payment payment = paymentRepository.findById(event.getPaymentId()).orElse(null);
        if (payment == null) {
            log.warn("Payment not found for id: {}", event.getPaymentId());
            return;
        }

        if (!payment.canBeRefunded()) {
            log.info("Payment {} cannot be refunded, status: {}", payment.getId(), payment.getStatus());
            return;
        }

        // Check if already refunded
        BigDecimal totalRefunded = refundRepository.calculateTotalRefundedAmount(payment.getId());
        if (totalRefunded != null && totalRefunded.compareTo(payment.getAmount()) >= 0) {
            log.info("Payment {} already fully refunded", payment.getId());
            return;
        }

        RefundRequest refundRequest = RefundRequest.builder()
                .paymentId(payment.getId())
                .amount(payment.getAmount())
                .reason(event.getReason() != null ? event.getReason() : "Order cancelled")
                .build();

        RefundResponse response = processRefund(refundRequest);

        if (response.getStatus() == RefundStatus.SUCCESS) {
            eventProducer.publishRefundCompleted(new RefundCompletedEvent(
                    event.getOrderId(),
                    payment.getId(),
                    event.getUserId(),
                    response.getAmount(),
                    response.getId(),
                    response.getReason()));
        }
    }

    private PaymentResponse mapToResponse(Payment payment) {
        return PaymentResponse.builder()
                .id(payment.getId())
                .orderId(payment.getOrderId())
                .idempotencyKey(payment.getIdempotencyKey())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .status(payment.getStatus())
                .paymentMethod(payment.getPaymentMethod())
                .gatewayTransactionId(payment.getGatewayTransactionId())
                .failureReason(payment.getFailureReason())
                .createdAt(payment.getCreatedAt())
                .updatedAt(payment.getUpdatedAt())
                .build();
    }

    private RefundResponse mapToRefundResponse(Refund refund) {
        return RefundResponse.builder()
                .id(refund.getId())
                .paymentId(refund.getPaymentId())
                .amount(refund.getAmount())
                .reason(refund.getReason())
                .status(refund.getStatus())
                .gatewayRefundId(refund.getGatewayRefundId())
                .createdAt(refund.getCreatedAt())
                .updatedAt(refund.getUpdatedAt())
                .build();
    }
}
