# Event-Driven Architecture Documentation

## Overview

This ecommerce system uses a choreography-based saga pattern for service-to-service communication via Apache Kafka. Events are published to Kafka topics and consumed by interested services.

## Architecture Diagram

```
┌─────────────────┐         ┌─────────────────┐         ┌─────────────────┐
│  Order Service  │         │Inventory Service│         │ Payment Service │
└────────┬────────┘         └────────┬────────┘         └────────┬────────┘
         │                           │                           │
         │ ORDER_PLACED              │                           │
         ├──────────────────────────►│                           │
         │                           │ INVENTORY_RESERVED        │
         │                           ├──────────────────────────►│
         │                           │                           │
         │                           │              PAYMENT_SUCCEEDED
         │◄──────────────────────────┼───────────────────────────┤
         │                           │◄──────────────────────────┤
         │                           │                           │
         │ ORDER_CONFIRMED           │ INVENTORY_CONFIRMED       │
         ├──────────────────────────►│◄──────────────────────────┤
         ▼                           ▼                           ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                        Notification Service                             │
│                    (ORDER_CONFIRMED, PAYMENT_FAILED, etc.)              │
└─────────────────────────────────────────────────────────────────────────┘
```

## Kafka Topics

| Topic               | Partitions | Key       | Description                        |
|---------------------|------------|-----------|-----------------------------------|
| order-events        | 6          | orderId   | Order lifecycle events            |
| inventory-events    | 6          | orderId   | Inventory reservation events      |
| payment-events      | 6          | orderId   | Payment processing events         |
| notification-events | 3          | userId    | Notification queue (future use)   |
| *-dlt               | 1          | -         | Dead letter topics for failures   |

## Consumer Groups

| Group ID                     | Service              | Topics Consumed              |
|------------------------------|----------------------|------------------------------|
| inventory-order-consumer     | inventory-service    | order-events                 |
| inventory-payment-consumer   | inventory-service    | payment-events               |
| payment-inventory-consumer   | payment-service      | inventory-events             |
| payment-order-consumer       | payment-service      | order-events                 |
| order-inventory-consumer     | order-service        | inventory-events             |
| order-payment-consumer       | order-service        | payment-events               |
| notification-order-consumer  | notification-service | order-events                 |
| notification-payment-consumer| notification-service | payment-events               |
| notification-inventory-consumer| notification-service | inventory-events           |

## Event Schemas

### Order Events

```json
// ORDER_PLACED
{
  "type": "ORDER_PLACED",
  "orderId": 123,
  "userId": 456,
  "totalAmount": 99.99,
  "timestamp": "2026-02-21T10:00:00Z",
  "items": [
    {"productId": 1, "productName": "iPhone", "quantity": 1, "price": 99.99}
  ],
  "paymentMethod": "CREDIT_CARD"
}

// ORDER_CONFIRMED
{
  "type": "ORDER_CONFIRMED",
  "orderId": 123,
  "userId": 456,
  "totalAmount": 99.99,
  "paymentId": 789,
  "timestamp": "2026-02-21T10:01:00Z"
}

// ORDER_CANCELLED
{
  "type": "ORDER_CANCELLED",
  "orderId": 123,
  "userId": 456,
  "totalAmount": 99.99,
  "reason": "Payment failed",
  "timestamp": "2026-02-21T10:01:00Z"
}
```

### Inventory Events

```json
// INVENTORY_RESERVED
{
  "type": "INVENTORY_RESERVED",
  "orderId": 123,
  "userId": 456,
  "reservationId": 100,
  "totalAmount": 99.99,
  "paymentMethod": "CREDIT_CARD",
  "items": [
    {"productId": 1, "quantity": 1, "availableAfterReservation": 49}
  ],
  "timestamp": "2026-02-21T10:00:30Z"
}

// INVENTORY_RESERVATION_FAILED
{
  "type": "INVENTORY_RESERVATION_FAILED",
  "orderId": 123,
  "userId": 456,
  "reason": "Insufficient stock",
  "failedItems": [
    {"productId": 1, "requestedQuantity": 10, "availableQuantity": 5, "reason": "Insufficient stock"}
  ],
  "timestamp": "2026-02-21T10:00:30Z"
}
```

### Payment Events

```json
// PAYMENT_SUCCEEDED
{
  "type": "PAYMENT_SUCCEEDED",
  "orderId": 123,
  "paymentId": 789,
  "userId": 456,
  "amount": 99.99,
  "transactionId": "TXN-123456",
  "paymentMethod": "CREDIT_CARD",
  "timestamp": "2026-02-21T10:01:00Z"
}

// PAYMENT_FAILED
{
  "type": "PAYMENT_FAILED",
  "orderId": 123,
  "paymentId": 789,
  "userId": 456,
  "amount": 99.99,
  "reason": "Insufficient funds",
  "paymentMethod": "CREDIT_CARD",
  "timestamp": "2026-02-21T10:01:00Z"
}
```

## Saga Flow: Happy Path

```
1. User places order
   └─► Order Service: 
       - Validates items via sync HTTP (product details, availability check)
       - Creates order (status: PENDING)
       - Publishes ORDER_PLACED event (includes items for downstream)

2. ORDER_PLACED event consumed by Inventory Service
   └─► Inventory Service:
       - Reserves stock for all items
       - Creates InventoryReservation records
       - Publishes INVENTORY_RESERVED event (includes paymentMethod, totalAmount)

3. INVENTORY_RESERVED event consumed by Payment Service
   └─► Payment Service:
       - Processes payment using paymentMethod from event
       - Publishes PAYMENT_SUCCEEDED event

4. PAYMENT_SUCCEEDED event consumed by:
   └─► Order Service: Updates order to CONFIRMED, publishes ORDER_CONFIRMED
   └─► Inventory Service: Confirms reservations (removes from reserved)
   └─► Notification Service: Sends order confirmation email

5. ORDER_CONFIRMED event consumed by Notification Service
   └─► Sends confirmation email and push notification
```

## Saga Flow: Compensation (Payment Failure)

```
1-3. Same as happy path until payment processing

4. Payment fails → PAYMENT_FAILED event published

5. PAYMENT_FAILED consumed by Order Service
   └─► Order Service:
       - Updates order to CANCELLED
       - Publishes ORDER_CANCELLED event

6. ORDER_CANCELLED consumed by:
   └─► Inventory Service: Releases reservations, restores stock
   └─► Notification Service: Sends payment failure notification
```

## Testing the Saga Flow

### Prerequisites

1. Start all services:
```bash
docker-compose up -d
```

2. Wait for all services to be healthy:
```bash
docker-compose ps
```

### Test Scenario 1: Successful Order

```bash
# 1. Create a user and get JWT token
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email": "test@example.com", "password": "password123", "name": "Test User"}'

# 2. Login and get token
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email": "test@example.com", "password": "password123"}' | jq -r '.token')

# 3. Create an order
curl -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $TOKEN" \
  -d '{
    "items": [{"productId": 1, "quantity": 1}],
    "paymentMethod": "CREDIT_CARD"
  }'

# 4. Watch the saga flow in logs
docker-compose logs -f order-service inventory-service payment-service notification-service
```

Expected log flow:
1. Order Service: "ORDER_PLACED event for orderId: X"
2. Inventory Service: "INVENTORY_RESERVED for orderId: X"
3. Payment Service: "PAYMENT_SUCCEEDED for orderId: X"
4. Order Service: "ORDER_CONFIRMED for orderId: X"
5. Notification Service: "📧 Sending order confirmation email"

### Test Scenario 2: Insufficient Inventory

```bash
# Create order for unavailable product (high quantity)
curl -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $TOKEN" \
  -d '{
    "items": [{"productId": 1, "quantity": 9999}],
    "paymentMethod": "CREDIT_CARD"
  }'
```

Expected: Order should fail at inventory check (sync validation before event).

### Monitoring via Kafka UI

Access Kafka UI at http://localhost:8087 to:
- View all topics and partitions
- Monitor consumer groups and lag
- Inspect messages in each topic

## Idempotency

All event handlers implement idempotency:
- Inventory Service checks if reservation already exists for orderId
- Payment Service checks if payment already processed for orderId
- Order Service checks current order status before state transitions

## Error Handling

- All consumers use `@RetryableTopic` with 3 retry attempts
- Failed messages after retries go to Dead Letter Topics (*-dlt)
- DLT handlers log errors for manual review

## Key Design Decisions

1. **Sync validation, async execution**: Product details and initial availability are checked synchronously before creating the order, but reservation and payment happen asynchronously via events.

2. **Order ID as partition key**: Ensures all events for the same order go to the same partition, maintaining ordering.

3. **Choreography over orchestration**: Each service reacts to events independently, reducing coupling.

4. **Event enrichment**: ORDER_PLACED includes items and paymentMethod so downstream services have all needed data.

5. **Reservation tracking**: InventoryReservation table tracks reservations by orderId, enabling proper compensation.
