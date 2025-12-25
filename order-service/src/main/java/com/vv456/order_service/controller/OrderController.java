package com.vv456.order_service.controller;

import com.vv456.order_service.dto.CreateOrderRequest;
import com.vv456.order_service.dto.OrderResponse;
import com.vv456.order_service.enums.OrderStatus;
import com.vv456.order_service.security.UserDetailsHelper;
import com.vv456.order_service.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    /**
     * Validate order items without creating order (for checkout validation)
     * POST /api/orders/validate
     */
    @PostMapping("/validate")
    public ResponseEntity<Map<String, Object>> validateOrder(
            @Valid @RequestBody CreateOrderRequest request,
            Authentication authentication) {
        
        Long userId = UserDetailsHelper.getUserIdFromAuthentication(authentication);
        log.info("Validate order request from user: {}", userId);
        
        Map<String, Object> validation = orderService.validateOrderItems(request);
        return ResponseEntity.ok(validation);
    }

    /**
     * Create a new order (reserves inventory - call only on checkout)
     * POST /api/orders
     */
    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            Authentication authentication) {
        
        Long userId = UserDetailsHelper.getUserIdFromAuthentication(authentication);
        log.info("Create order request from user: {}", userId);
        
        OrderResponse response = orderService.createOrder(request, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Process payment for an order
     * POST /api/orders/{orderId}/payment
     */
    @PostMapping("/{orderId}/payment")
    public ResponseEntity<OrderResponse> processPayment(
            @PathVariable Long orderId,
            @RequestBody Map<String, String> paymentRequest,
            Authentication authentication) {
        
        Long userId = UserDetailsHelper.getUserIdFromAuthentication(authentication);
        String paymentMethod = paymentRequest.getOrDefault("paymentMethod", "CREDIT_CARD");
        
        log.info("Process payment request for order: {} by user: {}", orderId, userId);
        
        OrderResponse response = orderService.processPayment(orderId, paymentMethod, userId);
        return ResponseEntity.ok(response);
    }

    /**
     * Cancel an order
     * POST /api/orders/{orderId}/cancel
     */
    @PostMapping("/{orderId}/cancel")
    public ResponseEntity<OrderResponse> cancelOrder(
            @PathVariable Long orderId,
            Authentication authentication) {
        
        Long userId = UserDetailsHelper.getUserIdFromAuthentication(authentication);
        log.info("Cancel order request for order: {} by user: {}", orderId, userId);
        
        OrderResponse response = orderService.cancelOrder(orderId, userId);
        return ResponseEntity.ok(response);
    }

    /**
     * Get order by ID
     * GET /api/orders/{orderId}
     */
    @GetMapping("/{orderId}")
    public ResponseEntity<OrderResponse> getOrderById(
            @PathVariable Long orderId,
            Authentication authentication) {
        
        Long userId = UserDetailsHelper.getUserIdFromAuthentication(authentication);
        log.debug("Get order request for order: {} by user: {}", orderId, userId);
        
        OrderResponse response = orderService.getOrderById(orderId, userId);
        return ResponseEntity.ok(response);
    }

    /**
     * Get all orders for authenticated user
     * GET /api/orders
     */
    @GetMapping
    public ResponseEntity<List<OrderResponse>> getUserOrders(Authentication authentication) {
        Long userId = UserDetailsHelper.getUserIdFromAuthentication(authentication);
        log.debug("Get all orders request for user: {}", userId);
        
        List<OrderResponse> orders = orderService.getUserOrders(userId);
        return ResponseEntity.ok(orders);
    }

    /**
     * Get orders by status for authenticated user
     * GET /api/orders/status/{status}
     */
    @GetMapping("/status/{status}")
    public ResponseEntity<List<OrderResponse>> getUserOrdersByStatus(
            @PathVariable String status,
            Authentication authentication) {
        
        Long userId = UserDetailsHelper.getUserIdFromAuthentication(authentication);
        log.debug("Get orders with status {} for user: {}", status, userId);
        
        OrderStatus orderStatus;
        try {
            orderStatus = OrderStatus.valueOf(status.toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid order status: {}", status);
            return ResponseEntity.badRequest().build();
        }
        
        List<OrderResponse> orders = orderService.getUserOrdersByStatus(userId, orderStatus);
        return ResponseEntity.ok(orders);
    }

    /**
     * Health check endpoint
     * GET /api/orders/health
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> healthCheck() {
        Map<String, String> health = new HashMap<>();
        health.put("status", "UP");
        health.put("service", "order-service");
        return ResponseEntity.ok(health);
    }
}


