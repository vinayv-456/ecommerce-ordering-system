---
name: Ecommerce System Architecture Analysis
overview: A comprehensive analysis of the Spring Cloud-based microservices ecommerce ordering system, covering all 8 backend services, the ordering process with SAGA pattern, and inter-service communication patterns using Feign clients and Kafka.
todos: []
isProject: false
---

# Ecommerce Ordering System - Architecture Analysis

## System Overview

This is a **Spring Cloud-based microservices architecture** built with:

- **Java 17**, **Spring Boot 3.2.0**, **Spring Cloud 2023.0.0**
- **8 Backend Services** + **1 Angular Frontend**
- **Event-driven** architecture using Apache Kafka
- **SAGA pattern** for distributed transactions

---

## 1. Microservices Architecture

```mermaid
flowchart TB
    subgraph client [Client Layer]
        FE[Frontend<br/>Angular 18<br/>Port 4200]
    end
    
    subgraph gateway [Gateway Layer]
        GW[API Gateway<br/>Port 8080]
    end
    
    subgraph discovery [Infrastructure]
        EU[Eureka Server<br/>Port 8761]
        CS[Config Server<br/>Port 8888]
        ZK[Zipkin<br/>Port 9411]
    end
    
    subgraph services [Business Services]
        AS[Auth Service<br/>Port 8082]
        IS[Inventory Service<br/>Port 8083]
        OS[Order Service<br/>Port 8084]
        PS[Payment Service<br/>Port 8085]
        CTS[Cart Service<br/>Port 8086]
    end
    
    subgraph messaging [Messaging]
        KF[Kafka<br/>order-events topic]
    end
    
    subgraph databases [Data Stores]
        AM[(Auth MySQL)]
        IM[(Inventory MySQL)]
        OM[(Order MySQL)]
        PM[(Payment MySQL)]
        CM[(Cart MongoDB)]
        CR[(Cart Redis)]
    end
    
    FE --> GW
    GW --> AS & IS & OS & PS & CTS
    AS & IS & OS & PS & CTS --> EU
    AS & IS & OS & PS & CTS --> CS
    AS & IS & OS & PS & CTS --> ZK
    
    OS --> KF
    
    AS --> AM
    IS --> IM
    OS --> OM
    PS --> PM
    CTS --> CM & CR
```



---

## 2. Service Details

### 2.1 Auth Service (Port 8082)

- **Purpose**: User registration, login, JWT token management
- **Database**: MySQL (`auth_service_db`)
- **Entity**: `User` (id, email, passwordHash, role, status)
- **Key Files**:
  - `[auth-service/src/.../controller/AuthController.java](auth-service/src/main/java/com/vv456/auth_service/controller/AuthController.java)`
  - `[auth-service/src/.../util/JwtUtil.java](auth-service/src/main/java/com/vv456/auth_service/util/JwtUtil.java)`
- **Endpoints**: `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me`

### 2.2 Inventory Service (Port 8083)

- **Purpose**: Product catalog and stock management with reservation system
- **Database**: MySQL (`inventory_service_db`)
- **Entities**: `Product`, `Inventory` (availableQuantity, reservedQuantity)
- **Key Files**:
  - `[Inventory-service/src/.../controller/ProductController.java](Inventory-service/src/main/java/com/vv456/Inventory_service/controller/ProductController.java)`
  - `[Inventory-service/src/.../controller/InventoryController.java](Inventory-service/src/main/java/com/vv456/Inventory_service/controller/InventoryController.java)`
  - `[Inventory-service/src/.../service/InventoryService.java](Inventory-service/src/main/java/com/vv456/Inventory_service/service/InventoryService.java)`
- **Key Feature**: Pessimistic locking to prevent overselling

### 2.3 Cart Service (Port 8086)

- **Purpose**: Shopping cart management with Redis caching
- **Database**: MongoDB (`cart_service_db`) + Redis
- **Models**: `Cart`, `CartItem`
- **Key Files**:
  - `[cart-service/src/.../controller/CartController.java](cart-service/src/main/java/com/vv456/cart_service/controller/CartController.java)`
  - `[cart-service/src/.../client/InventoryClient.java](cart-service/src/main/java/com/vv456/cart_service/client/InventoryClient.java)`
- **Key Feature**: Feign client with fallback for inventory validation

### 2.4 Order Service (Port 8084)

- **Purpose**: Order processing with SAGA orchestration
- **Database**: MySQL (`order_service_db`)
- **Entities**: `Order`, `OrderItem`
- **Key Files**:
  - `[order-service/src/.../service/OrderService.java](order-service/src/main/java/com/vv456/order_service/service/OrderService.java)` - SAGA implementation
  - `[order-service/src/.../event/OrderEventProducer.java](order-service/src/main/java/com/vv456/order_service/event/OrderEventProducer.java)` - Kafka producer
  - `[order-service/src/.../client/InventoryServiceClient.java](order-service/src/main/java/com/vv456/order_service/client/InventoryServiceClient.java)`
  - `[order-service/src/.../client/PaymentServiceClient.java](order-service/src/main/java/com/vv456/order_service/client/PaymentServiceClient.java)`

### 2.5 Payment Service (Port 8085)

- **Purpose**: Payment processing with idempotency and refund support
- **Database**: MySQL (`payment_service_db`)
- **Entities**: `Payment`, `Refund`
- **Key Files**:
  - `[payment-service/src/.../service/PaymentService.java](payment-service/src/main/java/com/vv456/payment_service/service/PaymentService.java)`
  - `[payment-service/src/.../gateway/PaymentGateway.java](payment-service/src/main/java/com/vv456/payment_service/gateway/PaymentGateway.java)`
- **Key Feature**: Idempotency via unique (orderId, idempotencyKey)

---

## 3. The Ordering Process (SAGA Pattern)

```mermaid
sequenceDiagram
    participant U as User/Frontend
    participant GW as API Gateway
    participant OS as Order Service
    participant IS as Inventory Service
    participant PS as Payment Service
    participant KF as Kafka

    U->>GW: POST /api/orders
    GW->>OS: Create Order Request
    
    Note over OS: Step 1: Validate Products
    OS->>IS: POST /api/products/batch
    IS-->>OS: Product details
    
    Note over OS: Step 2: Check Availability
    OS->>IS: POST /api/inventory/check/batch
    IS-->>OS: Availability status
    
    Note over OS: Step 3: Create Order (PENDING)
    OS->>OS: Save Order to DB
    
    Note over OS: Step 4: Reserve Inventory
    OS->>IS: POST /api/inventory/reserve
    IS-->>OS: Reservation success
    
    Note over OS: Step 5: Publish Event
    OS->>KF: OrderPlacedEvent
    OS-->>GW: Order Response (PENDING)
    GW-->>U: Order Created
    
    U->>GW: POST /api/orders/{id}/payment
    GW->>OS: Process Payment Request
    
    Note over OS: Step 6: Process Payment
    OS->>PS: POST /api/payments
    
    alt Payment Success
        PS-->>OS: Payment Success
        Note over OS: Step 7a: Confirm Order
        OS->>OS: Update Status to CONFIRMED
        OS->>KF: OrderConfirmedEvent
        OS-->>GW: Order Confirmed
    else Payment Failed
        PS-->>OS: Payment Failed
        Note over OS: Step 7b: Compensate
        OS->>IS: POST /api/inventory/release/{orderId}
        OS->>OS: Update Status to CANCELLED
        OS->>KF: OrderCancelledEvent
        OS-->>GW: Order Cancelled
    end
```



### Order Status Flow

```mermaid
stateDiagram-v2
    [*] --> PENDING: Order Created
    PENDING --> CONFIRMED: Payment Success
    PENDING --> CANCELLED: Payment Failed
    PENDING --> CANCELLED: Expired (15 min)
    PENDING --> CANCELLED: User Cancel
    CONFIRMED --> PROCESSING: Processing Started
    PROCESSING --> SHIPPED: Order Shipped
    SHIPPED --> DELIVERED: Delivery Complete
    CONFIRMED --> REFUNDED: Refund Processed
    CANCELLED --> [*]
    DELIVERED --> [*]
    REFUNDED --> [*]
```



### Key Order Service Code

```java
// order-service/.../service/OrderService.java (lines 144-266)
@Transactional
@CircuitBreaker(name = "orderService", fallbackMethod = "createOrderFallback")
public OrderResponse createOrder(CreateOrderRequest request, Long userId) {
    // Step 1: Batch fetch products
    List<ProductResponse> products = inventoryServiceClient.getProductsByIds(...);
    
    // Step 2: Check batch availability
    BatchAvailabilityCheckResponse availability = inventoryServiceClient.checkBatchAvailability(...);
    
    // Step 3: Create order with PENDING status
    Order order = Order.builder()
        .userId(userId)
        .status(OrderStatus.PENDING)
        .totalAmount(totalAmount)
        .build();
    order = orderRepository.save(order);
    
    // Step 4: Reserve inventory (compensation on failure)
    try {
        inventoryServiceClient.reserveInventory(reserveRequest);
    } catch (Exception e) {
        orderRepository.delete(order); // Compensating action
        throw new OrderException("Failed to reserve inventory");
    }
    
    // Step 5: Publish Kafka event
    orderEventProducer.publish(new OrderPlacedEvent(order.getId(), userId, totalAmount));
}
```

---

## 4. Inter-Service Communication

### 4.1 Synchronous Communication (Feign Clients)

```mermaid
flowchart LR
    subgraph orderSvc [Order Service]
        OS[OrderService]
    end
    
    subgraph clients [Feign Clients]
        IC[InventoryServiceClient]
        PC[PaymentServiceClient]
    end
    
    subgraph cartSvc [Cart Service]
        CT[CartService]
        CIC[InventoryClient]
    end
    
    subgraph targets [Target Services]
        IS[Inventory Service]
        PS[Payment Service]
    end
    
    OS --> IC --> IS
    OS --> PC --> PS
    CT --> CIC --> IS
```



**Feign Client Examples**:

```java
// order-service/.../client/InventoryServiceClient.java
@FeignClient(name = "inventory-service")
public interface InventoryServiceClient {
    @PostMapping("/api/products/batch")
    List<ProductResponse> getProductsByIds(@RequestBody BatchProductRequest request);
    
    @PostMapping("/api/inventory/reserve")
    Boolean reserveInventory(@RequestBody ReserveInventoryRequest request);
    
    @PostMapping("/api/inventory/release/{orderId}")
    void releaseInventory(@PathVariable("orderId") Long orderId);
}

// order-service/.../client/PaymentServiceClient.java
@FeignClient(name = "payment-service")
public interface PaymentServiceClient {
    @PostMapping("/api/payments")
    Map<String, Object> processPayment(@RequestBody ProcessPaymentRequest request);
}
```

### 4.2 Asynchronous Communication (Kafka)

**Topic**: `order-events` (3 partitions)

**Events**:


| Event                 | Trigger         | Data                                    |
| --------------------- | --------------- | --------------------------------------- |
| `OrderPlacedEvent`    | Order created   | orderId, userId, totalAmount            |
| `OrderConfirmedEvent` | Payment success | orderId, userId, totalAmount, paymentId |
| `OrderCancelledEvent` | Order cancelled | orderId, userId, totalAmount, reason    |


**Producer** (`[order-service/.../event/OrderEventProducer.java](order-service/src/main/java/com/vv456/order_service/event/OrderEventProducer.java)`):

```java
public void publish(OrderEvent event) {
    String key = String.valueOf(event.getUserId());
    kafkaTemplate.send("order-events", key, event);
}
```

**Consumer Patterns** (`[order-service/.../event/OrderEventListener.java](order-service/src/main/java/com/vv456/order_service/event/OrderEventListener.java)`):

- Auto-acknowledge listener
- Manual acknowledgment listener
- Retryable listener with Dead Letter Topic (DLT)

### 4.3 Service Discovery (Eureka)

All services register with Eureka Server at `http://eureka-server:8761`:

```yaml
eureka:
  client:
    serviceUrl:
      defaultZone: http://eureka-server:8761/eureka/
```

### 4.4 API Gateway Routing

```java
// api-gateway/.../config/GatewayConfig.java
.route("order-service", r -> r
    .path("/api/orders/**")
    .filters(f -> f
        .circuitBreaker(config -> config
            .setName("orderServiceCircuitBreaker")
            .setFallbackUri("forward:/fallback/order")))
    .uri("lb://order-service"))
```

---

## 5. Resilience Patterns

### 5.1 Circuit Breaker (Resilience4j)

```properties
# config-repo/order-service.properties
resilience4j.circuitbreaker.instances.orderService.slidingWindowSize=10
resilience4j.circuitbreaker.instances.orderService.failureRateThreshold=50
resilience4j.circuitbreaker.instances.orderService.waitDurationInOpenState=5s
```

### 5.2 Retry Configuration

```properties
resilience4j.retry.instances.orderService.maxAttempts=3
resilience4j.retry.instances.orderService.waitDuration=1s
resilience4j.retry.instances.orderService.enableExponentialBackoff=true
```

### 5.3 Feign Fallback

```java
// cart-service/.../client/InventoryClientFallback.java
@Component
public class InventoryClientFallback implements InventoryClient {
    @Override
    public InventoryCheckResponse checkProductAvailability(String productId) {
        return InventoryCheckResponse.builder()
            .name("Product information unavailable")
            .availableQuantity(0)
            .build();
    }
}
```

---

## 6. Key Design Patterns Summary


| Pattern                  | Implementation                                | Location                                      |
| ------------------------ | --------------------------------------------- | --------------------------------------------- |
| **SAGA (Orchestration)** | Order creation with compensating transactions | `order-service/.../service/OrderService.java` |
| **Circuit Breaker**      | Resilience4j on all inter-service calls       | Gateway, Order, Cart services                 |
| **API Gateway**          | Single entry point, routing, rate limiting    | `api-gateway`                                 |
| **Service Discovery**    | Eureka for dynamic registration               | All services                                  |
| **Database per Service** | Each service has its own database             | MySQL x4, MongoDB x1                          |
| **Event-Driven**         | Kafka for order lifecycle events              | Order Service                                 |
| **Pessimistic Locking**  | Inventory reservation                         | `InventoryService.java`                       |
| **Idempotency**          | Unique (orderId, idempotencyKey)              | Payment Service                               |


---

## 7. Configuration Management

**Config Server** reads from `[config-repo/](config-repo/)`:

- `auth-service.properties`
- `inventory-service.properties`
- `order-service.properties`
- `payment-service.properties`
- `cart-service.properties`
- `api-gateway.properties`

**Profiles**: `local`, `docker`, `native`, `lab`

---

## 8. Distributed Tracing

All services integrate with **Zipkin** for request tracing:

```properties
management.tracing.sampling.probability=1.0
management.zipkin.tracing.endpoint=http://zipkin:9411/api/v2/spans
```

---

## 9. Complete Request Flow Example

**User places an order**:

1. **Frontend** -> `POST /api/orders` to **API Gateway** (8080)
2. **Gateway** routes to **Order Service** (8084) via `lb://order-service`
3. **Order Service** calls **Inventory Service** (8083) via Feign to validate/reserve
4. **Order Service** saves order with `PENDING` status
5. **Order Service** publishes `OrderPlacedEvent` to Kafka
6. **Frontend** -> `POST /api/orders/{id}/payment` to process payment
7. **Order Service** calls **Payment Service** (8085) via Feign
8. On success: Order updated to `CONFIRMED`, `OrderConfirmedEvent` published
9. On failure: Inventory released, Order set to `CANCELLED`, `OrderCancelledEvent` published

