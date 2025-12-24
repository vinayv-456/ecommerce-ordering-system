package com.vv456.payment_service.controller;

import com.vv456.payment_service.dto.*;
import com.vv456.payment_service.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    // Main endpoint called by Order Service - includes full idempotency support
    @PostMapping
    public ResponseEntity<PaymentResponse> processPayment(@Valid @RequestBody PaymentRequest request) {
        log.info("Received payment request for order: {}", request.getOrderId());
        
        PaymentResponse response = paymentService.processPayment(request);
        
        if (response.isSuccess()) {
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } else {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<PaymentResponse> getPaymentById(@PathVariable Long id) {
        log.info("Fetching payment with id: {}", id);
        PaymentResponse response = paymentService.getPaymentById(id);
        return ResponseEntity.ok(response);
    }

    // Used by Order Service to check payment status for an order
    @GetMapping("/order/{orderId}")
    public ResponseEntity<List<PaymentResponse>> getPaymentsByOrderId(@PathVariable Long orderId) {
        log.info("Fetching payments for order: {}", orderId);
        List<PaymentResponse> responses = paymentService.getPaymentsByOrderId(orderId);
        return ResponseEntity.ok(responses);
    }

    // For timeout recovery - Order Service can poll this
    @GetMapping("/{id}/status")
    public ResponseEntity<PaymentResponse> getPaymentStatus(@PathVariable Long id) {
        log.info("Checking payment status for id: {}", id);
        PaymentResponse response = paymentService.getPaymentStatus(id);
        return ResponseEntity.ok(response);
    }

    // Used when order is cancelled or partially cancelled
    @PostMapping("/{id}/refund")
    public ResponseEntity<RefundResponse> processRefund(
            @PathVariable Long id,
            @Valid @RequestBody RefundRequest request) {
        
        log.info("Received refund request for payment: {}", id);
        request.setPaymentId(id);
        
        RefundResponse response = paymentService.processRefund(request);
        
        if (response.isSuccess()) {
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } else {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
    }

    @GetMapping("/{id}/refunds")
    public ResponseEntity<List<RefundResponse>> getRefundsByPaymentId(@PathVariable Long id) {
        log.info("Fetching refunds for payment: {}", id);
        List<RefundResponse> responses = paymentService.getRefundsByPaymentId(id);
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("Payment Service is healthy");
    }
}

