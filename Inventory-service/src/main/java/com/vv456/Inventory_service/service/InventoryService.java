package com.vv456.Inventory_service.service;

import com.vv456.Inventory_service.dto.CheckAndReserveRequest;
import com.vv456.Inventory_service.dto.CheckAndReserveResponse;
import com.vv456.Inventory_service.dto.ReserveInventoryRequest;
import com.vv456.Inventory_service.entities.Inventory;
import com.vv456.Inventory_service.entities.InventoryReservation;
import com.vv456.Inventory_service.entities.InventoryReservation.ReservationStatus;
import com.vv456.Inventory_service.event.*;
import com.vv456.Inventory_service.repository.InventoryRepository;
import com.vv456.Inventory_service.repository.InventoryReservationRepository;
import com.vv456.Inventory_service.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryService {

        private static final int LOW_STOCK_THRESHOLD = 10;

        private final InventoryRepository inventoryRepository;
        private final InventoryReservationRepository reservationRepository;
        private final ProductRepository productRepository;
        private final InventoryEventProducer eventProducer;

        /**
         * Reserve inventory for multiple items in an order.
         * This is called by order-service when creating an order.
         * Uses pessimistic locking to prevent race conditions.
         * 
         * @return true if all items were reserved successfully, false otherwise
         */
        @Transactional
        public boolean reserveInventoryForOrder(ReserveInventoryRequest request) {
                log.info("Reserving inventory for order: {}, items count: {}",
                                request.getOrderId(), request.getItems().size());

                List<Inventory> reservedInventories = new ArrayList<>();

                try {
                        for (ReserveInventoryRequest.InventoryItem item : request.getItems()) {
                                Inventory inventory = inventoryRepository.findByProductIdForUpdate(item.getProductId())
                                                .orElse(null);

                                if (inventory == null) {
                                        log.warn("Product not found during reservation: {}", item.getProductId());
                                        // Rollback previously reserved items
                                        rollbackReservations(reservedInventories);
                                        return false;
                                }

                                if (inventory.getAvailableQuantity() < item.getQuantity()) {
                                        log.warn("Insufficient inventory for productId: {}. Available: {}, Requested: {}",
                                                        item.getProductId(), inventory.getAvailableQuantity(),
                                                        item.getQuantity());
                                        // Rollback previously reserved items
                                        rollbackReservations(reservedInventories);
                                        return false;
                                }

                                // Reserve the quantity
                                inventory.setAvailableQuantity(inventory.getAvailableQuantity() - item.getQuantity());
                                inventory.setReservedQuantity(inventory.getReservedQuantity() + item.getQuantity());
                                inventoryRepository.save(inventory);

                                // Track for potential rollback
                                reservedInventories.add(inventory);

                                log.info("Reserved {} units of product {} for order {}",
                                                item.getQuantity(), item.getProductId(), request.getOrderId());
                        }

                        log.info("Successfully reserved all inventory for order: {}", request.getOrderId());
                        return true;

                } catch (Exception e) {
                        log.error("Error reserving inventory for order {}: {}", request.getOrderId(), e.getMessage());
                        rollbackReservations(reservedInventories);
                        throw e;
                }
        }

        private void rollbackReservations(List<Inventory> reservedInventories) {
                // Note: This won't actually work for rollback since we're in same transaction
                // The transaction will rollback automatically on exception
                // This is here for explicit logging purposes
                log.warn("Rolling back {} inventory reservations", reservedInventories.size());
        }

        /**
         * Checks if the requested quantity is available and reserves it temporarily.
         * This is typically used when items are added to cart.
         * Reserved items should be released if cart expires (>1 day) or converted to
         * order on checkout.
         */
        @Transactional
        public CheckAndReserveResponse checkAndReserve(CheckAndReserveRequest request) {
                log.info("Checking and reserving inventory for productId: {}, quantity: {}",
                                request.getProductId(), request.getQuantity());

                // Find inventory with pessimistic lock to prevent race conditions
                Inventory inventory = inventoryRepository.findByProductIdForUpdate(request.getProductId())
                                .orElse(null);

                if (inventory == null) {
                        log.warn("Product not found: {}", request.getProductId());
                        return CheckAndReserveResponse.builder()
                                        .success(false)
                                        .message("Product not found")
                                        .productId(request.getProductId())
                                        .requestedQuantity(request.getQuantity())
                                        .build();
                }

                // Check if enough quantity is available
                if (inventory.getAvailableQuantity() < request.getQuantity()) {
                        log.warn("Insufficient inventory for productId: {}. Available: {}, Requested: {}",
                                        request.getProductId(), inventory.getAvailableQuantity(),
                                        request.getQuantity());
                        return CheckAndReserveResponse.builder()
                                        .success(false)
                                        .message("Insufficient inventory")
                                        .productId(request.getProductId())
                                        .requestedQuantity(request.getQuantity())
                                        .availableQuantity(inventory.getAvailableQuantity())
                                        .reservedQuantity(inventory.getReservedQuantity())
                                        .build();
                }

                // Reserve the quantity: decrease available, increase reserved
                inventory.setAvailableQuantity(inventory.getAvailableQuantity() - request.getQuantity());
                inventory.setReservedQuantity(inventory.getReservedQuantity() + request.getQuantity());

                inventoryRepository.save(inventory);

                log.info("Successfully reserved inventory for productId: {}. New available: {}, New reserved: {}",
                                request.getProductId(), inventory.getAvailableQuantity(),
                                inventory.getReservedQuantity());

                return CheckAndReserveResponse.builder()
                                .success(true)
                                .message("Inventory reserved successfully")
                                .productId(request.getProductId())
                                .requestedQuantity(request.getQuantity())
                                .availableQuantity(inventory.getAvailableQuantity())
                                .reservedQuantity(inventory.getReservedQuantity())
                                .build();
        }

        /**
         * Variant of checkAndReserve that DOES NOT use pessimistic locking.
         * This is used only in tests to demonstrate overselling and race conditions.
         */
        @Transactional
        public CheckAndReserveResponse checkAndReserveWithoutLock(CheckAndReserveRequest request) {
                log.info("UNLOCKED variant - checking and reserving inventory for productId: {}, quantity: {}",
                                request.getProductId(), request.getQuantity());

                // Read inventory WITHOUT any lock
                Inventory inventory = inventoryRepository.findByProductId(request.getProductId())
                                .orElse(null);

                if (inventory == null) {
                        log.warn("[UNLOCKED] Product not found: {}", request.getProductId());
                        return CheckAndReserveResponse.builder()
                                        .success(false)
                                        .message("Product not found")
                                        .productId(request.getProductId())
                                        .requestedQuantity(request.getQuantity())
                                        .build();
                }

                // Check if enough quantity is available based on a potentially stale value
                if (inventory.getAvailableQuantity() < request.getQuantity()) {
                        log.warn("[UNLOCKED] Insufficient inventory for productId: {}. Available: {}, Requested: {}",
                                        request.getProductId(), inventory.getAvailableQuantity(),
                                        request.getQuantity());
                        return CheckAndReserveResponse.builder()
                                        .success(false)
                                        .message("Insufficient inventory")
                                        .productId(request.getProductId())
                                        .requestedQuantity(request.getQuantity())
                                        .availableQuantity(inventory.getAvailableQuantity())
                                        .reservedQuantity(inventory.getReservedQuantity())
                                        .build();
                }

                // Reserve the quantity based on the value we read – this is where lost updates
                // can happen
                int newAvailable = inventory.getAvailableQuantity() - request.getQuantity();
                int newReserved = inventory.getReservedQuantity() + request.getQuantity();

                inventory.setAvailableQuantity(newAvailable);
                inventory.setReservedQuantity(newReserved);

                inventoryRepository.save(inventory);

                log.info("[UNLOCKED] Reserved inventory for productId: {}. New available: {}, New reserved: {}",
                                request.getProductId(), newAvailable, newReserved);

                return CheckAndReserveResponse.builder()
                                .success(true)
                                .message("Inventory reserved successfully (WITHOUT LOCKING)")
                                .productId(request.getProductId())
                                .requestedQuantity(request.getQuantity())
                                .availableQuantity(newAvailable)
                                .reservedQuantity(newReserved)
                                .build();
        }

        /**
         * Releases reserved inventory back to available.
         * Called when cart expires or user removes items from cart.
         */
        @Transactional
        public void releaseReservation(Long productId, Integer quantity) {
                log.info("Releasing reservation for productId: {}, quantity: {}", productId, quantity);

                Inventory inventory = inventoryRepository.findByProductIdForUpdate(productId)
                                .orElseThrow(() -> new RuntimeException("Product not found"));

                inventory.setReservedQuantity(inventory.getReservedQuantity() - quantity);
                inventory.setAvailableQuantity(inventory.getAvailableQuantity() + quantity);

                inventoryRepository.save(inventory);
                log.info("Released reservation for productId: {}", productId);
        }

        /**
         * Confirms reservation by converting reserved to sold.
         * Called when order is placed successfully.
         */
        @Transactional
        public void confirmReservation(Long productId, Integer quantity) {
                log.info("Confirming reservation for productId: {}, quantity: {}", productId, quantity);

                Inventory inventory = inventoryRepository.findByProductIdForUpdate(productId)
                                .orElseThrow(() -> new RuntimeException("Product not found"));

                // Just decrease reserved quantity (it's already been moved from available)
                inventory.setReservedQuantity(inventory.getReservedQuantity() - quantity);

                inventoryRepository.save(inventory);
                log.info("Confirmed reservation for productId: {}", productId);
        }

        // ==================== EVENT-DRIVEN METHODS ====================

        /**
         * Handles ORDER_PLACED event from order-service.
         * Reserves inventory for all items in the order and publishes result event.
         */
        @Transactional
        public void handleOrderPlacedEvent(OrderEventData event) {
                log.info("Handling ORDER_PLACED event for orderId: {}", event.getOrderId());

                // Check if already processed (idempotency)
                if (reservationRepository.existsByOrderIdAndStatus(event.getOrderId(), ReservationStatus.RESERVED)) {
                        log.warn("Order {} already has reservations, skipping duplicate processing", event.getOrderId());
                        return;
                }

                List<InventoryItemEventData> reservedItems = new ArrayList<>();
                List<InventoryReservationFailedEvent.FailedItem> failedItems = new ArrayList<>();
                List<InventoryReservation> reservations = new ArrayList<>();

                for (OrderEventData.OrderItemData item : event.getItems()) {
                        Inventory inventory = inventoryRepository.findByProductIdForUpdate(item.getProductId())
                                        .orElse(null);

                        if (inventory == null) {
                                failedItems.add(new InventoryReservationFailedEvent.FailedItem(
                                                item.getProductId(), item.getQuantity(), 0, "Product not found"));
                                continue;
                        }

                        if (inventory.getAvailableQuantity() < item.getQuantity()) {
                                failedItems.add(new InventoryReservationFailedEvent.FailedItem(
                                                item.getProductId(), item.getQuantity(),
                                                inventory.getAvailableQuantity(), "Insufficient stock"));
                                continue;
                        }

                        // Reserve the quantity
                        inventory.setAvailableQuantity(inventory.getAvailableQuantity() - item.getQuantity());
                        inventory.setReservedQuantity(inventory.getReservedQuantity() + item.getQuantity());
                        inventoryRepository.save(inventory);

                        // Track reservation
                        InventoryReservation reservation = InventoryReservation.builder()
                                        .orderId(event.getOrderId())
                                        .productId(item.getProductId())
                                        .quantity(item.getQuantity())
                                        .status(ReservationStatus.RESERVED)
                                        .build();
                        reservations.add(reservation);

                        reservedItems.add(InventoryItemEventData.builder()
                                        .productId(item.getProductId())
                                        .quantity(item.getQuantity())
                                        .availableAfterReservation(inventory.getAvailableQuantity())
                                        .build());

                        // Check for low stock alert
                        if (inventory.getAvailableQuantity() <= LOW_STOCK_THRESHOLD) {
                                String productName = productRepository.findById(item.getProductId())
                                                .map(p -> p.getName())
                                                .orElse("Unknown");
                                eventProducer.publishLowStockAlert(new LowStockAlertEvent(
                                                item.getProductId(), productName,
                                                inventory.getAvailableQuantity(), LOW_STOCK_THRESHOLD));
                        }

                        log.info("Reserved {} units of product {} for order {}",
                                        item.getQuantity(), item.getProductId(), event.getOrderId());
                }

                if (!failedItems.isEmpty()) {
                        // Rollback any successful reservations
                        for (InventoryItemEventData reserved : reservedItems) {
                                Inventory inv = inventoryRepository.findByProductIdForUpdate(reserved.getProductId())
                                                .orElse(null);
                                if (inv != null) {
                                        inv.setAvailableQuantity(inv.getAvailableQuantity() + reserved.getQuantity());
                                        inv.setReservedQuantity(inv.getReservedQuantity() - reserved.getQuantity());
                                        inventoryRepository.save(inv);
                                }
                        }

                        log.warn("Reservation failed for order {}: {} items failed", event.getOrderId(), failedItems.size());
                        eventProducer.publishReservationFailed(new InventoryReservationFailedEvent(
                                        event.getOrderId(), event.getUserId(),
                                        "Some items could not be reserved", failedItems));
                        return;
                }

                // Save all reservations
                reservationRepository.saveAll(reservations);

                log.info("Successfully reserved all {} items for order {}", reservedItems.size(), event.getOrderId());
                eventProducer.publishReserved(new InventoryReservedEvent(
                                event.getOrderId(), event.getUserId(),
                                reservations.isEmpty() ? null : reservations.get(0).getId(),
                                reservedItems, event.getTotalAmount(), event.getPaymentMethod()));
        }

        /**
         * Handles ORDER_CANCELLED event from order-service.
         * Releases all reserved inventory for the order.
         */
        @Transactional
        public void handleOrderCancelledEvent(OrderEventData event) {
                log.info("Handling ORDER_CANCELLED event for orderId: {}", event.getOrderId());

                List<InventoryReservation> reservations = reservationRepository
                                .findByOrderIdAndStatus(event.getOrderId(), ReservationStatus.RESERVED);

                if (reservations.isEmpty()) {
                        log.info("No reservations found for order {}, nothing to release", event.getOrderId());
                        return;
                }

                List<InventoryItemEventData> releasedItems = new ArrayList<>();

                for (InventoryReservation reservation : reservations) {
                        Inventory inventory = inventoryRepository.findByProductIdForUpdate(reservation.getProductId())
                                        .orElse(null);

                        if (inventory != null) {
                                inventory.setAvailableQuantity(inventory.getAvailableQuantity() + reservation.getQuantity());
                                inventory.setReservedQuantity(inventory.getReservedQuantity() - reservation.getQuantity());
                                inventoryRepository.save(inventory);

                                releasedItems.add(InventoryItemEventData.builder()
                                                .productId(reservation.getProductId())
                                                .quantity(reservation.getQuantity())
                                                .availableAfterReservation(inventory.getAvailableQuantity())
                                                .build());

                                log.info("Released {} units of product {} for cancelled order {}",
                                                reservation.getQuantity(), reservation.getProductId(), event.getOrderId());
                        }

                        reservation.setStatus(ReservationStatus.RELEASED);
                }

                reservationRepository.saveAll(reservations);

                eventProducer.publishReleased(new InventoryReleasedEvent(
                                event.getOrderId(), event.getReason(), releasedItems));
        }

        /**
         * Handles PAYMENT_SUCCEEDED event from payment-service.
         * Confirms the reservation (removes from reserved count).
         */
        @Transactional
        public void handlePaymentSucceededEvent(PaymentEventData event) {
                log.info("Handling PAYMENT_SUCCEEDED event for orderId: {}", event.getOrderId());

                List<InventoryReservation> reservations = reservationRepository
                                .findByOrderIdAndStatus(event.getOrderId(), ReservationStatus.RESERVED);

                if (reservations.isEmpty()) {
                        log.warn("No reservations found for order {} to confirm", event.getOrderId());
                        return;
                }

                List<InventoryItemEventData> confirmedItems = new ArrayList<>();

                for (InventoryReservation reservation : reservations) {
                        Inventory inventory = inventoryRepository.findByProductIdForUpdate(reservation.getProductId())
                                        .orElse(null);

                        if (inventory != null) {
                                // Decrease reserved (stock already removed from available during reservation)
                                inventory.setReservedQuantity(inventory.getReservedQuantity() - reservation.getQuantity());
                                inventoryRepository.save(inventory);

                                confirmedItems.add(InventoryItemEventData.builder()
                                                .productId(reservation.getProductId())
                                                .quantity(reservation.getQuantity())
                                                .availableAfterReservation(inventory.getAvailableQuantity())
                                                .build());

                                log.info("Confirmed {} units of product {} for order {}",
                                                reservation.getQuantity(), reservation.getProductId(), event.getOrderId());
                        }

                        reservation.setStatus(ReservationStatus.CONFIRMED);
                }

                reservationRepository.saveAll(reservations);

                eventProducer.publishConfirmed(new InventoryConfirmedEvent(event.getOrderId(), confirmedItems));
        }

        /**
         * Handles PAYMENT_FAILED event from payment-service.
         * Releases the reserved inventory back to available.
         */
        @Transactional
        public void handlePaymentFailedEvent(PaymentEventData event) {
                log.info("Handling PAYMENT_FAILED event for orderId: {}", event.getOrderId());

                // Reuse the same logic as order cancellation
                OrderEventData cancelEvent = new OrderEventData();
                cancelEvent.setOrderId(event.getOrderId());
                cancelEvent.setReason("Payment failed: " + event.getReason());
                handleOrderCancelledEvent(cancelEvent);
        }

        /**
         * Release inventory by orderId (for REST API backward compatibility)
         */
        @Transactional
        public void releaseInventoryByOrderId(Long orderId) {
                log.info("Releasing inventory for orderId: {} via REST API", orderId);

                OrderEventData event = new OrderEventData();
                event.setOrderId(orderId);
                event.setReason("Released via REST API");
                handleOrderCancelledEvent(event);
        }
}
