# Solution Design Document (SSD)
## E-Commerce Ordering System

---

## Version History

| Version | Date       | Description                           |
|--------:|------------|---------------------------------------|
| v1.0    | 2026-01-22 | Initial design document               |

---

## Executive Summary

This project is a **microservices-based e-commerce ordering system** built using Spring Boot and Spring Cloud. The system demonstrates a comprehensive product ordering flow while addressing advanced distributed system challenges including **SAGA pattern implementation**, **concurrent request handling**, **circuit breakers**, **distributed tracing**, and **service discovery**. The architecture supports high scalability, fault tolerance, and data consistency across multiple services.

---

## Purpose of Solution Design Document

This document provides a comprehensive overview of the e-commerce ordering system's architecture, design patterns, technology stack, and implementation details. It serves as a reference for developers, architects, and stakeholders to understand the system's structure, data flows, and technical decisions.

---

## Project Background

The e-commerce ordering system was designed to showcase best practices in building distributed microservices architectures. It addresses real-world challenges such as:
- Managing distributed transactions across multiple services
- Handling concurrent inventory updates without overselling
- Ensuring data consistency in eventual consistency scenarios
- Implementing resilience patterns for fault tolerance
- Securing APIs with JWT-based authentication

---

## Project Team

- **Backend Developers**: Microservices implementation (Spring Boot)
- **Frontend Developers**: Angular UI development
- **DevOps Engineers**: Docker containerization and deployment
- **Database Administrators**: Database design and optimization
- **Solution Architects**: System architecture and design patterns

---

## Point of Contact

- **Project Owner**: vv456
- **Technical Lead**: Development Team

---

## Business Requirements

### Core Functionality
1. **User Authentication**: Secure registration and login with JWT tokens
2. **Product Catalog**: Browse and search available products
3. **Shopping Cart**: Add, update, and remove items from cart
4. **Inventory Management**: Real-time stock tracking and reservation
5. **Order Processing**: Create orders with inventory reservation
6. **Payment Processing**: Process payments and handle failures
7. **Order History**: View past orders and their status

### Non-Functional Requirements
1. **High Availability**: Services must be resilient to failures
2. **Scalability**: Horizontal scaling of individual services
3. **Performance**: Low latency for critical operations
4. **Data Consistency**: Maintain consistency across distributed transactions
5. **Security**: Secure API endpoints and user data
6. **Observability**: Distributed tracing and monitoring

---

## Scope

### In Scope
- User registration and authentication
- Product catalog management
- Shopping cart with Redis caching
- Inventory reservation and release
- Order creation and management
- Payment processing simulation
- SAGA pattern for distributed transactions
- API Gateway
- Service discovery with Eureka
- Centralized configuration with Config Server
- Distributed tracing with Zipkin
- Circuit breakers with Resilience4j
- Docker containerization
- Angular frontend application

### Out of Scope
- Product recommendation engine
- Customer reviews and ratings
- Admin panel for product management

---

## Success Criteria

1. **Functional Completeness**: All core features implemented and working
2. **Data Consistency**: No inventory overselling under concurrent requests
3. **SAGA Pattern**: Successful compensation on transaction failures
4. **Resilience**: System handles service failures gracefully
5. **Test Coverage**: Critical flows have integration tests

---

## Solution Overview

### Architecture Pattern
**Microservices Architecture** with the following characteristics:
- **Service Independence**: Each service has its own database
- **API Gateway**: Single entry point for all client requests
- **Service Discovery**: Dynamic service registration and discovery
- **Centralized Configuration**: Externalized configuration management
- **Distributed Tracing**: Request tracking across services
- **Circuit Breakers**: Fault tolerance and fallback mechanisms

### Key Design Patterns
1. **SAGA Pattern**: Orchestrated distributed transactions
2. **Circuit Breaker**: Resilience4j for fault tolerance
3. **API Gateway**: Routing, rate limiting, and load balancing
4. **Database per Service**: Data isolation and independence

---

## System Architecture

### Microservices Overview

```
┌─────────────────────────────────────────────────────────────────┐
│                         API Gateway (8080)                       │
│                    Rate Limiting │ Routing │ Load Balancing      │
└───────────────────────────┬─────────────────────────────────────┘
                            │
            ┌───────────────┼───────────────┐
            │               │               │
            ▼               ▼               ▼
    ┌──────────────┐ ┌──────────────┐ ┌──────────────┐
    │ Auth Service │ │ Cart Service │ │Order Service │
    │   (8082)     │ │   (8086)     │ │   (8084)     │
    │              │ │              │ │              │
    │  MySQL DB    │ │  MongoDB     │ │  MySQL DB    │
    │              │ │  Redis Cache │ │              │
    └──────────────┘ └──────┬───────┘ └──────┬───────┘
                            │                 │
                            │        ┌────────┼────────┐
                            │        │                 │
                            ▼        ▼                 ▼
                    ┌──────────────┐         ┌──────────────┐
                    │ Inventory    │         │  Payment     │
                    │   Service    │         │  Service     │
                    │   (8083)     │         │   (8085)     │
                    │              │         │              │
                    │  MySQL DB    │         │  MySQL DB    │
                    └──────────────┘         └──────────────┘

┌──────────────────────────────────────────────────────────────────┐
│                    Infrastructure Services                        │
│                                                                   │
│  Eureka Server (8761)  │  Config Server (8888)  │  Zipkin (9411) │
└──────────────────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────────────────┐
│                      Frontend (Angular - 4200)                    │
└──────────────────────────────────────────────────────────────────┘
```

### Service Descriptions

| Service              | Port | Database | Purpose                                      |
|----------------------|------|----------|----------------------------------------------|
| **API Gateway**      | 8080 | Redis    | Entry point, routing, rate limiting          |
| **Eureka Server**    | 8761 | -        | Service discovery and registration           |
| **Config Server**    | 8888 | -        | Centralized configuration management         |
| **Auth Service**     | 8082 | MySQL    | User authentication and JWT token management |
| **Cart Service**     | 8086 | MongoDB  | Shopping cart with Redis caching             |
| **Inventory Service**| 8083 | MySQL    | Product catalog and stock management         |
| **Order Service**    | 8084 | MySQL    | Order processing and SAGA orchestration      |
| **Payment Service**  | 8085 | MySQL    | Payment processing                           |
| **Zipkin**           | 9411 | -        | Distributed tracing                          |
| **Frontend**         | 4200 | -        | Angular web application                      |

---

## Product Ordering Flow

### High-Level Flow

```
User → Browse Products → Add to Cart → Checkout → Order Created (PENDING)
                                          ↓
                            Inventory Reserved (SAGA Step 1)
                                          ↓
                            Process Payment (SAGA Step 2)
                                          ↓
                        ┌─────────────────┴─────────────────┐
                        ▼                                   ▼
                Payment Success                     Payment Failure
                        ▼                                   ▼
              Order CONFIRMED                    Release Inventory (Compensate)
                                                           ▼
                                                  Order CANCELLED
```

### Detailed Sequence Diagram

```
User          Frontend      API Gateway    Auth         Cart          Inventory     Order         Payment
│                 │              │          │            │               │            │              │
│──Register──────>│              │          │            │               │            │              │
│                 │──POST /auth/register───>│────────────>│            │               │            │              │
│<────JWT Token───────────────────────────────────────────│            │               │            │              │
│                 │              │          │            │               │            │              │
│──Login─────────>│              │          │            │               │            │              │
│                 │──POST /auth/login──────>│────────────>│            │               │            │              │
│<────JWT Token───────────────────────────────────────────│            │               │            │              │
│                 │              │          │            │               │            │              │
│──Browse────────>│              │          │            │               │            │              │
│                 │──GET /products─────────>│────────────┼───────────────>│            │              │
│<────Product List────────────────────────────────────────────────────────│            │              │
│                 │              │          │            │               │            │              │
│──Add to Cart───>│              │          │            │               │            │              │
│                 │──POST /cart/items──────>│────────────┼──────────────>│            │              │
│                 │              │          │            │──Check Stock──────────────>│              │
│                 │              │          │            │<──Available────────────────│              │
│<────Cart Updated────────────────────────────────────────│               │            │              │
│                 │              │          │            │               │            │              │
│──Checkout──────>│              │          │            │               │            │              │
│                 │──POST /orders──────────>│────────────┼───────────────┼───────────>│              │
│                 │              │          │            │               │            │              │
│                 │              │          │            │               │            │──Validate───>│
│                 │              │          │            │               │            │<─Products────│
│                 │              │          │            │               │            │              │
│                 │              │          │            │               │<──Reserve──│              │
│                 │              │          │            │               │──Success───>│              │
│                 │              │          │            │               │            │              │
│                 │              │          │            │               │            │──Save Order──│
│<────Order Created (PENDING)──────────────────────────────────────────────────────────│              │
│                 │              │          │            │               │            │              │
│──Pay Order─────>│              │          │            │               │            │              │
│                 │              │          │            │               │            │              │
│                 │──POST /orders/{id}/payment────────────────────────────────────────>│              │
│                 │              │          │            │               │            │──Process────>│
│                 │              │          │            │               │            │<──Success────│
│                 │              │          │            │               │            │              │
│                 │              │          │            │               │            │──Update──────│
│                 │              │          │            │               │            │  (CONFIRMED) │
│<────Order Confirmed──────────────────────────────────────────────────────────────────│              │
│                 │              │          │            │               │            │              │
```

### SAGA Pattern Implementation (Failure Scenario)

```
Order Service                Inventory Service         Payment Service
      │                              │                         │
      │──1. Create Order (PENDING)───│                         │
      │                              │                         │
      │──2. Reserve Inventory───────>│                         │
      │<─────Success─────────────────│                         │
      │                              │                         │
      │──3. Process Payment─────────────────────────────────────>│
      │                              │                         │
      │<─────FAILED──────────────────────────────────────────────│
      │                              │                         │
      │──4. Release Inventory───────>│ (Compensating Action)   │
      │<─────Success─────────────────│                         │
      │                              │                         │
      │──5. Update Order (CANCELLED)─│                         │
      │                              │                         │
```

---

## Technology Stack

### Backend Technologies
| Technology                | Version | Purpose                              |
|---------------------------|---------|--------------------------------------|
| **Java**                  | 17      | Programming language                 |
| **Spring Boot**           | 3.2.0   | Microservices framework              |
| **Spring Cloud**          | 2023.0.0| Cloud-native patterns                |
| **Spring Security**       | 3.2.0   | Authentication and authorization     |
| **Spring Data JPA**       | 3.2.0   | Database access                      |
| **Spring Data MongoDB**   | 3.2.0   | MongoDB access                       |
| **Hibernate**             | 6.x     | ORM framework                        |
| **MySQL**                 | 8.0     | Relational database                  |
| **MongoDB**               | 7.0     | NoSQL database (Cart Service)        |
| **Redis**                 | 7.2     | Caching and rate limiting            |
| **Flyway**                | 9.x     | Database migration                   |
| **Resilience4j**          | 2.x     | Circuit breaker and resilience       |
| **OpenFeign**             | 4.x     | Declarative REST client              |
| **JWT (jjwt)**            | 0.12.x  | Token-based authentication           |
| **Lombok**                | 1.18.x  | Code generation                      |
| **Maven**                 | 3.9.x   | Build tool                           |

### Infrastructure Technologies
| Technology                | Version | Purpose                              |
|---------------------------|---------|--------------------------------------|
| **Netflix Eureka**        | 4.x     | Service discovery                    |
| **Spring Cloud Config**   | 4.x     | Centralized configuration            |
| **Spring Cloud Gateway**  | 4.x     | API Gateway                          |
| **Zipkin**                | Latest  | Distributed tracing                  |
| **Docker**                | Latest  | Containerization                     |
| **Docker Compose**        | Latest  | Multi-container orchestration        |

### Frontend Technologies
| Technology                | Version | Purpose                              |
|---------------------------|---------|--------------------------------------|
| **Angular**               | Latest  | Frontend framework                   |
| **TypeScript**            | 5.x     | Programming language                 |
| **RxJS**                  | 7.x     | Reactive programming                 |
| **Bootstrap**             | 5.x     | UI framework                         |

---

## Functional Requirements

### 1. Authentication Service
- **User Registration**: Create new user accounts with email, password, name, phone
- **User Login**: Authenticate users and issue JWT tokens
- **Token Validation**: Validate JWT tokens for protected endpoints
- **Password Security**: Bcrypt hashing for passwords
- **Database**: MySQL with Flyway migrations

### 2. Cart Service
- **Add to Cart**: Add products with quantity to user's cart
- **Update Cart**: Modify product quantities in cart
- **Remove from Cart**: Remove products from cart
- **View Cart**: Retrieve current cart contents
- **Cart Validation**: Validate cart items against inventory before checkout
- **Cart Persistence**: MongoDB for cart storage
- **Cart Caching**: Redis for fast cart retrieval
- **Cart Expiration**: Automatic cart cleanup after 30 days

### 3. Inventory Service
- **Product Catalog**: CRUD operations for products
- **Stock Management**: Track available quantity per product
- **Availability Check**: Check if products are in stock
- **Batch Operations**: Batch check availability for multiple products
- **Inventory Reservation**: Reserve stock for orders (pessimistic locking)
- **Inventory Release**: Release reserved stock on order cancellation
- **Concurrent Handling**: Prevent overselling under high concurrency
- **Transaction Management**: REQUIRES_NEW propagation for reservations

### 4. Order Service
- **Order Creation**: Create orders from cart items (SAGA orchestrator)
- **Order Validation**: Validate order items before processing
- **Inventory Coordination**: Reserve inventory for orders
- **Payment Coordination**: Process payments via Payment Service
- **Order Status**: Track order lifecycle (PENDING → CONFIRMED/CANCELLED)
- **Order History**: List user's orders with filtering
- **Order Cancellation**: Cancel orders and release inventory
- **Rollback Mechanism**: Compensate on failures (release inventory)
- **Circuit Breaker**: Resilience4j for fault tolerance

### 5. Payment Service
- **Payment Processing**: Simulate payment transactions
- **Payment Status**: Track payment success/failure
- **Idempotency**: Prevent duplicate payment processing
- **Payment History**: Store payment records

---

## Technical Requirements

### 1. Concurrency and Locking
**Problem**: Multiple users attempting to purchase the same product simultaneously can lead to overselling.

**Solution**:
- **Pessimistic Locking**: `@Lock(LockModeType.PESSIMISTIC_WRITE)` on inventory queries
- **Transaction Isolation**: `REPEATABLE_READ` isolation level
- **Transaction Propagation**: `REQUIRES_NEW` for inventory reservation to ensure separate transactions

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT i FROM Inventory i WHERE i.product.id = :productId")
Optional<Inventory> findByProductIdWithLock(@Param("productId") Long productId);
```

### 2. Distributed Transaction Management (SAGA Pattern)
**Problem**: Maintaining consistency across multiple services without distributed transactions.

**Solution**: **Orchestration-based SAGA** in Order Service
- **Step 1**: Validate products (Inventory Service)
- **Step 2**: Create order (Order Service)
- **Step 3**: Reserve inventory (Inventory Service)
- **Step 4**: Process payment (Payment Service)
- **Compensation**: Release inventory if payment fails

```java
// Saga execution flow
try {
    order = createOrder();
    inventoryReserved = reserveInventory(order);
    if (!inventoryReserved) {
        deleteOrder(order);  // Compensate
        throw exception;
    }
} catch (Exception e) {
    if (order != null) deleteOrder(order);  // Compensate
    throw exception;
}
```

### 3. Database Indexing
**Requirement**: Efficient order retrieval by user and status

**Indexes**:
```sql
CREATE INDEX idx_order_user_id ON orders(user_id);
CREATE INDEX idx_order_status ON orders(status);
CREATE INDEX idx_order_user_status ON orders(user_id, status);
CREATE INDEX idx_order_created_at ON orders(created_at);
```

### 4. Circuit Breaker
**Configuration** (Resilience4j):
```java
@CircuitBreaker(name = "orderService", fallbackMethod = "createOrderFallback")
public OrderResponse createOrder(CreateOrderRequest request, Long userId) {
    // Business logic
}

public OrderResponse createOrderFallback(CreateOrderRequest request, Long userId, Exception e) {
    throw new OrderException("Order service temporarily unavailable");
}
```

### 6. Distributed Tracing
**Configuration** (Zipkin + Micrometer):
- **Sampling Rate**: 100% in development, 10% in production
- **Trace Propagation**: B3 headers across services
- **Integration**: All services report to Zipkin

---

## Database Design

### Auth Service (MySQL)

**users**
```sql
CREATE TABLE users (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    email VARCHAR(255) UNIQUE NOT NULL,
    password VARCHAR(255) NOT NULL,
    name VARCHAR(255) NOT NULL,
    phone VARCHAR(20),
    enabled BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_email (email)
);
```

### Inventory Service (MySQL)

**products**
```sql
CREATE TABLE products (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    price DECIMAL(10, 2) NOT NULL,
    image_url VARCHAR(500),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_name (name)
);
```

**inventory**
```sql
CREATE TABLE inventory (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT UNIQUE NOT NULL,
    available_quantity INT NOT NULL DEFAULT 0,
    reserved_quantity INT NOT NULL DEFAULT 0,
    total_quantity INT NOT NULL DEFAULT 0,
    version BIGINT DEFAULT 0,  -- Optimistic locking
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (product_id) REFERENCES products(id),
    INDEX idx_product_id (product_id)
);
```

**reservations**
```sql
CREATE TABLE reservations (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_id BIGINT UNIQUE NOT NULL,
    status VARCHAR(50) NOT NULL,  -- RESERVED, RELEASED, COMMITTED
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_order_id (order_id),
    INDEX idx_status (status)
);
```

**reservation_items**
```sql
CREATE TABLE reservation_items (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    reservation_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    quantity INT NOT NULL,
    FOREIGN KEY (reservation_id) REFERENCES reservations(id) ON DELETE CASCADE,
    FOREIGN KEY (product_id) REFERENCES products(id),
    INDEX idx_reservation_id (reservation_id)
);
```

### Order Service (MySQL)

**orders**
```sql
CREATE TABLE orders (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    status VARCHAR(50) NOT NULL,  -- PENDING, CONFIRMED, CANCELLED, SHIPPED, DELIVERED
    total_amount DECIMAL(10, 2) NOT NULL,
    payment_id BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_user_id (user_id),
    INDEX idx_status (status),
    INDEX idx_user_status (user_id, status),
    INDEX idx_created_at (created_at)
);
```

**order_items**
```sql
CREATE TABLE order_items (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    product_name VARCHAR(255) NOT NULL,
    quantity INT NOT NULL,
    price DECIMAL(10, 2) NOT NULL,
    subtotal DECIMAL(10, 2) NOT NULL,
    FOREIGN KEY (order_id) REFERENCES orders(id) ON DELETE CASCADE,
    INDEX idx_order_id (order_id),
    INDEX idx_product_id (product_id)
);
```

### Payment Service (MySQL)

**payments**
```sql
CREATE TABLE payments (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    amount DECIMAL(10, 2) NOT NULL,
    payment_method VARCHAR(50) NOT NULL,
    status VARCHAR(50) NOT NULL,  -- PENDING, SUCCESS, FAILED
    idempotency_key VARCHAR(255) UNIQUE,
    transaction_id VARCHAR(255),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_order_id (order_id),
    INDEX idx_user_id (user_id),
    INDEX idx_status (status),
    INDEX idx_idempotency_key (idempotency_key)
);
```

### Cart Service (MongoDB)

**carts**
```javascript
{
  _id: ObjectId,
  userId: String (indexed),
  items: [
    {
      productId: String,
      productName: String,
      price: Decimal128,
      quantity: Number,
      imageUrl: String,
      available: Boolean,
      availableStock: Number,
      addedAt: Date
    }
  ],
  createdAt: Date,
  updatedAt: Date,
  expiresAt: Date (TTL index)
}
```

---

## API Endpoints

### Authentication Service (Port 8082)

| Method | Endpoint                  | Description                    | Auth Required |
|--------|---------------------------|--------------------------------|---------------|
| POST   | `/api/auth/register`      | Register new user              | No            |
| POST   | `/api/auth/login`         | Login user                     | No            |
| GET    | `/api/auth/me`            | Get current user info          | Yes           |

### Cart Service (Port 8086)

| Method | Endpoint                  | Description                    | Auth Required |
|--------|---------------------------|--------------------------------|---------------|
| GET    | `/api/cart`               | Get user's cart                | Yes           |
| POST   | `/api/cart/items`         | Add item to cart               | Yes           |
| PUT    | `/api/cart/items/{id}`    | Update cart item quantity      | Yes           |
| DELETE | `/api/cart/items/{id}`    | Remove item from cart          | Yes           |
| DELETE | `/api/cart`               | Clear cart                     | Yes           |
| GET    | `/api/cart/validate`      | Validate cart items            | Yes           |

### Inventory Service (Port 8083)

| Method | Endpoint                         | Description                    | Auth Required |
|--------|----------------------------------|--------------------------------|---------------|
| GET    | `/api/products`                  | Get all products               | No            |
| GET    | `/api/products/{id}`             | Get product by ID              | No            |
| POST   | `/api/products`                  | Create product                 | Yes (Admin)   |
| PUT    | `/api/products/{id}`             | Update product                 | Yes (Admin)   |
| DELETE | `/api/products/{id}`             | Delete product                 | Yes (Admin)   |
| GET    | `/api/inventory/{id}/check`      | Check product availability     | Yes           |
| POST   | `/api/inventory/batch/check`     | Batch availability check       | Yes           |
| POST   | `/api/inventory/reserve`         | Reserve inventory              | Yes           |
| POST   | `/api/inventory/release/{orderId}`| Release inventory             | Yes           |

### Order Service (Port 8084)

| Method | Endpoint                         | Description                    | Auth Required |
|--------|----------------------------------|--------------------------------|---------------|
| POST   | `/api/orders/validate`           | Validate order items           | Yes           |
| POST   | `/api/orders`                    | Create order                   | Yes           |
| POST   | `/api/orders/{id}/payment`       | Process payment for order      | Yes           |
| GET    | `/api/orders`                    | Get user's orders              | Yes           |
| GET    | `/api/orders/{id}`               | Get order by ID                | Yes           |
| PUT    | `/api/orders/{id}/cancel`        | Cancel order                   | Yes           |
| GET    | `/api/orders/status/{status}`    | Get orders by status           | Yes           |

### Payment Service (Port 8085)

| Method | Endpoint                    | Description                    | Auth Required |
|--------|-----------------------------|--------------------------------|---------------|
| POST   | `/api/payments`             | Process payment                | Yes           |
| GET    | `/api/payments/{id}`        | Get payment by ID              | Yes           |
| GET    | `/api/payments/order/{id}`  | Get payment by order ID        | Yes           |

---

## Security Architecture

### Authentication Flow
1. User registers via `/auth/register` → Password hashed with BCrypt → Stored in database
2. User logs in via `/auth/login` → Credentials validated → JWT token issued
3. Client includes JWT in `Authorization: Bearer <token>` header
4. API Gateway validates token
5. Services extract user ID from JWT for authorization

### JWT Token Structure
```json
{
  "sub": "user@example.com",
  "userId": 123,
  "iat": 1234567890,
  "exp": 1234571490,
  "roles": ["USER"]
}
```

### Security Configuration
- **Password Hashing**: BCrypt with strength 12
- **Token Expiration**: 1 hour
- **HTTPS**: Required in production
- **CORS**: Configured for frontend origin
- **Rate Limiting**: Applied at API Gateway
- **SQL Injection**: Prevented via JPA parameterized queries
- **XSS Protection**: Headers configured in Spring Security

---

## Deployment Architecture

### Docker Compose Setup
All services are containerized and orchestrated using Docker Compose with the following features:
- **Health Checks**: Each service has health check endpoints
- **Depends On**: Services wait for dependencies to be healthy
- **Networks**: All services on `ecommerce-network` bridge
- **Volumes**: Persistent storage for databases
- **Environment Variables**: Configuration via `.env` file

### Service Startup Order
1. **Infrastructure Services**: Eureka, Config Server, Zipkin, Redis
2. **Database Services**: MySQL instances, MongoDB
3. **Core Services**: Auth, Inventory, Payment
4. **Dependent Services**: Cart, Order (depend on Inventory)
5. **Gateway**: API Gateway (depends on all services)
6. **Frontend**: Angular application

### Environment Variables
```bash
MYSQL_ROOT_PASSWORD=<password>
MONGO_ROOT_PASSWORD=<password>
JWT_SECRET=<secret>
```

---

## Monitoring and Observability

### Distributed Tracing (Zipkin)
- **URL**: http://localhost:9411
- **Purpose**: Trace requests across microservices
- **Integration**: Micrometer Tracing with B3 propagation
- **Sampling**: 100% in development

### Service Health Checks
All services expose actuator endpoints:
- **Health**: `/actuator/health`
- **Info**: `/actuator/info`
- **Metrics**: `/actuator/metrics`

### Logging
- **Framework**: SLF4J + Logback
- **Format**: JSON structured logging (production)
- **Levels**: INFO (production), DEBUG (development)
- **Correlation**: Trace ID included in logs

---

## Resilience Patterns

### Circuit Breaker (Resilience4j)
```yaml
resilience4j.circuitbreaker:
  instances:
    orderService:
      slidingWindowSize: 10
      minimumNumberOfCalls: 5
      failureRateThreshold: 50
      waitDurationInOpenState: 10s
      permittedNumberOfCallsInHalfOpenState: 3
```

### Retry Pattern
- **Max Attempts**: 3
- **Backoff**: Exponential (2s, 4s, 8s)
- **Retry Conditions**: Network errors, 5xx responses

### Timeout Configuration
- **Read Timeout**: 10s
- **Connect Timeout**: 5s
- **Applied**: All Feign clients

---

## Testing Strategy

### Unit Tests
- **Framework**: JUnit 5
- **Mocking**: Mockito
- **Coverage Target**: 70%+

### Integration Tests
- **Database**: Testcontainers for MySQL/MongoDB
- **API Testing**: MockMvc / WebTestClient
- **Critical Flows**:
  - Order creation with inventory reservation
  - Payment processing with rollback
  - Concurrent inventory updates

### Load Testing
- **Tool**: JMeter / Gatling
- **Scenarios**:
  - Concurrent order creation
  - High-frequency inventory checks
  - Cart operations under load

---

## Key Technical Achievements

### 1. SAGA Pattern Implementation
✓ Orchestration-based SAGA in Order Service
✓ Compensating transactions on failure
✓ Idempotency for payment processing

### 2. Concurrency Handling
✓ Pessimistic locking for inventory
✓ Transaction propagation (REQUIRES_NEW)
✓ Prevention of overselling under high load

### 3. Distributed Systems
✓ Service discovery with Eureka
✓ Centralized configuration
✓ Circuit breakers and fallbacks
✓ Distributed tracing with Zipkin

### 4. Performance Optimization
✓ Redis caching for cart data
✓ Batch operations for inventory checks
✓ Database indexing for queries
✓ Connection pooling

### 5. Production Readiness
✓ Docker containerization
✓ Health checks and graceful shutdown
✓ Structured logging
✓ API documentation (OpenAPI)

---

## Assumptions and Considerations

### Assumptions
1. Payment gateway is simulated (not real integration)
2. Single region deployment (no multi-region setup)
3. Product images stored as URLs (not in system)
4. Email notifications out of scope
5. Admin panel for product management not included

### Considerations
1. **Eventual Consistency**: Some operations may have slight delays
2. **Network Partitions**: Circuit breakers handle service unavailability
3. **Database Scaling**: Services can scale independently with database read replicas
4. **Message Queue**: Can be added for async communication (future enhancement)
5. **API Versioning**: Not implemented (future consideration)

---

## Risks and Dependencies

### Risks
| Risk                              | Mitigation Strategy                                    |
|-----------------------------------|--------------------------------------------------------|
| Service failure cascade           | Circuit breakers, timeouts, fallback methods           |
| Inventory overselling             | Pessimistic locking, transaction isolation             |
| Payment processing failure        | SAGA compensation, retry mechanisms                    |
| Database connection pool exhaustion| Connection pool tuning, monitoring                     |
| High latency under load           | Caching, batch operations, database indexing           |
| Data inconsistency                | SAGA pattern, transaction management                   |

### Dependencies
| Dependency                | Version | Critical | Mitigation                              |
|---------------------------|---------|----------|-----------------------------------------|
| MySQL                     | 8.0     | Yes      | Database replication, backups           |
| MongoDB                   | 7.0     | Yes      | Replica set, backups                    |
| Redis                     | 7.2     | Medium   | Redis Sentinel, fallback to database    |
| Eureka Server             | Latest  | High     | Multiple Eureka instances               |
| Zipkin                    | Latest  | Low      | Optional, system works without tracing  |

---

## Future Enhancements

### Short Term
1. Admin panel for product and order management
2. Email notifications for order status
3. Order tracking and shipping integration
4. Product search with Elasticsearch
5. Wishlist functionality

### Medium Term
1. Message queue integration (RabbitMQ/Kafka)
2. Event-driven architecture for order updates
3. Multi-currency support
4. Real payment gateway integration (Stripe/PayPal)
5. Product reviews and ratings

### Long Term
1. Recommendation engine based on purchase history
2. Mobile applications (iOS/Android)
3. Multi-region deployment
4. Advanced analytics and reporting
5. Machine learning for fraud detection

---

## Conclusion

This e-commerce ordering system demonstrates a production-grade microservices architecture with advanced distributed system patterns. The implementation showcases:

- **SAGA Pattern** for distributed transaction management
- **Concurrency Control** preventing inventory overselling
- **Resilience Patterns** ensuring system reliability
- **Observability** through distributed tracing
- **Scalability** via independent service scaling

The system is designed for extensibility, maintainability, and operational excellence, providing a solid foundation for a real-world e-commerce platform.

---

## References

### Documentation
- Spring Boot Documentation: https://spring.io/projects/spring-boot
- Spring Cloud Documentation: https://spring.io/projects/spring-cloud
- SAGA Pattern: https://microservices.io/patterns/data/saga.html
- Circuit Breaker Pattern: https://resilience4j.readme.io/

### Repository
- GitHub: https://github.com/vv456/ecommerce-ordering-system

---

**Document Version**: 1.0  
**Last Updated**: January 22, 2026  
**Status**: Active Development
