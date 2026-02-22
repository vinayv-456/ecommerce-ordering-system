# Kafka Hands-On Learning

Phases 1–9 of the Kafka learning plan are implemented. This guide helps you run and verify each concept.

## Quick Start

1. Start Kafka and related services:

   ```bash
   docker-compose up -d zookeeper kafka kafka-init kafka-ui
   ```

2. Start the full stack (including order-service):

   ```bash
   docker-compose up -d
   ```

3. Kafka UI: http://localhost:8087
   - View the `order-events` topic and its 3 partitions

## What Was Implemented

### Phase 1: Kafka Infrastructure

- **Zookeeper** + **Kafka** (Confluent 7.5)
- **order-events** topic with 3 partitions, replication factor 1
- **Kafka UI** on port 8087

### Phase 2: Producer

- Order Service publishes:
  - `OrderPlacedEvent` – after order created and inventory reserved
  - `OrderConfirmedEvent` – after payment succeeds
  - `OrderCancelledEvent` – on cancel or payment failure
- Events use `userId` as the Kafka key → same user’s events go to the same partition

### Phase 3: Consumer

- `OrderEventListener` in order-service consumes from `order-events`
- Consumer group: `order-events-logger`
- Logs each event with partition and offset

## Learning Checkpoints

1. **Topics & Partitions**: Place an order and inspect `order-events` in Kafka UI. You should see messages in one of the 3 partitions.
2. **Partitioning by key**: Place orders for different users and check that events for the same user end up in the same partition.
3. **Consumer**: Watch order-service logs for lines like:
   ```
   [Kafka] Received OrderPlacedEvent | orderId=X userId=Y amount=... | partition=N offset=M
   ```

## Connection Details

| Context                          | Bootstrap servers |
| -------------------------------- | ----------------- |
| Services in Docker               | `kafka:9092`      |
| Local (IDE) with Kafka in Docker | `localhost:29092` |

## Phase 4: Partition Keys & Message Ordering

### Concept

Kafka guarantees message ordering **within a partition**, but not across partitions. To ensure related messages are processed in order, use a **partition key**.

```
Producer sends: key = "user-101"
                ↓
Kafka computes: hash("user-101") % 3 = 1
                ↓
Message goes to: Partition 1
```

All messages with the same key go to the same partition → **ordering guaranteed per key**.

### How It Works in Our Code

In `OrderEventProducer.java`:

```java
String key = String.valueOf(event.getUserId());
kafkaTemplate.send(TOPIC_ORDER_EVENTS, key, event);
```

This means:
- All events for User 101 → same partition → processed in order
- Events for User 202 may go to a different partition
- User 101's OrderPlaced always comes before OrderConfirmed

### Hands-On Exercise

1. Place 3 orders for user ID 1:
   ```bash
   curl -X POST http://localhost:8082/api/orders -H "Content-Type: application/json" \
     -d '{"userId":1,"items":[{"productId":1,"quantity":1}]}'
   ```

2. Place 2 orders for user ID 2

3. Check Kafka UI (http://localhost:8087):
   - Navigate to Topics → order-events → Messages
   - Filter by partition
   - All user 1 events should be in the same partition
   - User 2 events may be in a different partition

4. Check order-service logs:
   ```
   [Kafka] Received OrderPlacedEvent | userId=1 | partition=1 offset=0
   [Kafka] Received OrderPlacedEvent | userId=1 | partition=1 offset=1
   [Kafka] Received OrderPlacedEvent | userId=2 | partition=0 offset=0
   ```

### Why This Matters

| Scenario | Without Key | With Key (userId) |
|----------|-------------|-------------------|
| User places order then cancels | Cancel might process before Place | Guaranteed: Place → Cancel |
| Payment confirmation | Might arrive out of order | Guaranteed order per user |
| Event replay | Inconsistent state | Consistent per-user state |

## Phase 5: Async Publishing & Callbacks

### Concept

Kafka producers are **asynchronous by default**. When you call `kafkaTemplate.send()`, it returns immediately with a `CompletableFuture`. The actual send happens in the background.

```
send() called → Returns immediately → Background thread sends to Kafka
                     ↓                            ↓
              Continue your code           Success or Failure callback
```

### How It Works in Our Code

In `OrderEventProducer.java`:

```java
CompletableFuture<SendResult<String, Object>> future = 
    kafkaTemplate.send(TOPIC_ORDER_EVENTS, key, event);

future.whenComplete((result, ex) -> {
    if (ex != null) {
        log.error("Failed to publish event {}: {}", event, ex.getMessage());
    } else if (result != null) {
        log.debug("Published to partition {} offset {}", 
            result.getRecordMetadata().partition(),
            result.getRecordMetadata().offset());
    }
});
```

### Callback Information Available

On **success** (`SendResult`):
| Field | Description |
|-------|-------------|
| `getRecordMetadata().partition()` | Which partition received the message |
| `getRecordMetadata().offset()` | Position in that partition |
| `getRecordMetadata().timestamp()` | When Kafka received it |
| `getRecordMetadata().topic()` | Topic name |

On **failure** (`Exception`):
| Exception Type | Cause |
|---------------|-------|
| `TimeoutException` | Broker not responding |
| `SerializationException` | Can't serialize the message |
| `RecordTooLargeException` | Message exceeds max size |

### Sync vs Async Publishing

```java
// Async (default) - fire and forget with callback
kafkaTemplate.send(topic, key, event);

// Sync - block until acknowledged (use sparingly)
kafkaTemplate.send(topic, key, event).get();  // blocks!
kafkaTemplate.send(topic, key, event).get(10, TimeUnit.SECONDS);  // with timeout
```

### Hands-On Exercise

1. Set log level to DEBUG in `order-service.properties`:
   ```properties
   logging.level.com.vv456.order_service.event=DEBUG
   ```

2. Place an order and watch logs for:
   ```
   Published event OrderPlacedEvent to partition 1 offset 5
   ```

3. Stop Kafka container and try placing an order:
   ```bash
   docker stop kafka
   ```
   Watch for timeout errors in the callback.

## Phase 6: Multiple Consumer Instances & Partition Assignment

### Concept

When multiple consumers share the same **consumer group**, Kafka distributes partitions among them. This enables horizontal scaling.

```
Topic: order-events (3 partitions)
Consumer Group: order-events-logger

1 Consumer:
  Consumer-1 → [Partition 0, 1, 2]  (handles all)

2 Consumers:
  Consumer-1 → [Partition 0, 1]
  Consumer-2 → [Partition 2]

3 Consumers:
  Consumer-1 → [Partition 0]
  Consumer-2 → [Partition 1]
  Consumer-3 → [Partition 2]

4 Consumers:
  Consumer-1 → [Partition 0]
  Consumer-2 → [Partition 1]
  Consumer-3 → [Partition 2]
  Consumer-4 → [IDLE - no partition]  ← More consumers than partitions!
```

### Consumer Group Behaviors

| Scenario | Behavior |
|----------|----------|
| Same group, same topic | Partitions split (load balancing) |
| Different groups, same topic | Each group gets ALL messages (fan-out) |
| Consumer joins | Rebalance: partitions redistributed |
| Consumer leaves/crashes | Rebalance: its partitions reassigned |

### Hands-On Exercise: Load Balancing (Same Group)

1. Scale order-service to 2 instances:
   ```bash
   docker-compose up -d --scale order-service=2
   ```

   > **Note:** The docker-compose.yml has been configured to allow scaling:
   > - `container_name` is commented out (each container needs unique name)
   > - Port is set to `"8082"` (dynamic host port assignment)

2. Find the dynamically assigned ports:
   ```bash
   docker-compose ps order-service
   ```
   
   Output will show something like:
   ```
   NAME                           PORTS
   ecommerce-order-service-1      0.0.0.0:32768->8082/tcp
   ecommerce-order-service-2      0.0.0.0:32769->8082/tcp
   ```

3. Watch logs of both instances:
   ```bash
   docker-compose logs -f order-service
   ```

   Or individually:
   ```bash
   docker logs -f ecommerce-ordering-system-order-service-1
   docker logs -f ecommerce-ordering-system-order-service-2
   ```

4. Place several orders and observe:
   - Each instance only receives messages from its assigned partitions
   - Messages are distributed across instances
   - Look for different partition numbers in the logs

5. Scale back to 1 instance:
   ```bash
   docker-compose up -d --scale order-service=1
   ```
   
   Watch the remaining instance pick up all 3 partitions after rebalancing.

### Hands-On Exercise: Fan-Out (Different Groups)

1. Create a second listener with a different group ID in your code:

   ```java
   @KafkaListener(
       topics = "order-events",
       groupId = "order-events-analytics"  // Different group!
   )
   public void handleForAnalytics(OrderEvent event) {
       log.info("[Analytics] Received {}", event.getClass().getSimpleName());
   }
   ```

2. Now both listeners receive ALL messages:
   - `order-events-logger` group: for logging
   - `order-events-analytics` group: for analytics

### Rebalancing

When consumers join or leave, Kafka triggers a **rebalance**:

```
Before: Consumer-1 has [P0, P1, P2]
        Consumer-2 joins
        
Rebalance triggered...

After:  Consumer-1 has [P0, P1]
        Consumer-2 has [P2]
```

During rebalance, message consumption pauses briefly. Design your consumers to handle this gracefully.

## Phase 7: Manual Acknowledgment

### Concept

By default, Kafka auto-commits offsets after your listener method returns. With **manual acknowledgment**, you control exactly when the offset is committed.

```
Auto-ack (default):
  Message received → Method runs → Method returns → Offset committed automatically

Manual-ack:
  Message received → Method runs → YOU call acknowledge() → Offset committed
                                 → If you don't call it → Message redelivered later
```

### Why Use Manual Acknowledgment?

| Scenario | Auto-ack Problem | Manual-ack Solution |
|----------|------------------|---------------------|
| Database write fails | Offset committed, message lost | Don't acknowledge, retry later |
| External API call fails | Offset committed, message lost | Don't acknowledge, retry later |
| Partial batch processing | All-or-nothing commit | Acknowledge each successfully |

### How It Works in Our Code

**Configuration** in `KafkaConfig.java`:

```java
@Bean
public ConcurrentKafkaListenerContainerFactory<String, Object> manualAckListenerContainerFactory(
        ConsumerFactory<String, Object> consumerFactory
) {
    ConcurrentKafkaListenerContainerFactory<String, Object> factory =
            new ConcurrentKafkaListenerContainerFactory<>();
    factory.setConsumerFactory(consumerFactory);
    factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL);
    return factory;
}
```

**Listener** in `OrderEventListener.java`:

```java
@KafkaListener(
        topics = "order-events",
        groupId = "order-events-manual-ack",
        containerFactory = "manualAckListenerContainerFactory"
)
public void handleOrderEventWithManualAck(
        OrderEvent event,
        @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
        @Header(KafkaHeaders.OFFSET) long offset,
        Acknowledgment acknowledgment  // Injected by Spring
) {
    try {
        // Process the event...
        processEvent(event);
        
        // Only acknowledge after successful processing
        acknowledgment.acknowledge();
        
    } catch (Exception e) {
        // Don't acknowledge - message will be redelivered
        log.error("Processing failed, will retry: {}", e.getMessage());
    }
}
```

### Acknowledgment Modes

| Mode | Behavior |
|------|----------|
| `RECORD` | Auto-commit after each record processed |
| `BATCH` | Auto-commit after all records in poll batch processed |
| `MANUAL` | You must call `acknowledgment.acknowledge()` |
| `MANUAL_IMMEDIATE` | Commits immediately when you call acknowledge |

### Hands-On Exercise

1. Place an order and watch logs for both listeners:
   ```
   [Kafka] Received OrderPlacedEvent | partition=1 offset=10
   [Kafka-ManualAck] Processing OrderPlacedEvent | partition=1 offset=10
   [Kafka-ManualAck] Acknowledged offset 10 on partition 1
   ```

2. Add a simulated failure (temporarily modify code):
   ```java
   if (event.getOrderId() % 2 == 0) {
       throw new RuntimeException("Simulated failure");
   }
   ```

3. Observe:
   - Auto-ack listener: processes all messages, commits all
   - Manual-ack listener: skips failed messages, they'll be retried

## Phase 8: Dead Letter Topic (DLT)

### Concept

A **Dead Letter Topic** (DLT) is a dedicated topic for messages that couldn't be processed after all retry attempts. Instead of losing the message or blocking the queue, failed messages are moved to the DLT for later analysis or manual intervention.

```
Message arrives → Attempt 1: FAIL → Retry (1s delay)
                            → Attempt 2: FAIL → Retry (2s delay)
                            → Attempt 3: FAIL → Send to DLT
                            
DLT stores:
  - Original message
  - Exception details
  - Metadata (partition, offset, timestamp)
```

### Why Use DLT?

| Without DLT | With DLT |
|-------------|----------|
| Failed messages lost forever | Preserved for analysis |
| Processing blocks on poison messages | Queue keeps flowing |
| No visibility into failures | Centralized failure tracking |
| Manual investigation difficult | All context preserved |

### How It Works in Our Code

**Topic Creation** in `docker-compose.yml`:

```yaml
kafka-topics --create --topic order-events-dlt --partitions 1 ...
```

**Retryable Listener with DLT** in `OrderEventListener.java`:

```java
@RetryableTopic(
        attempts = "3",                                    // Max 3 attempts
        backoff = @Backoff(delay = 1000, multiplier = 2.0, maxDelay = 10000),
        dltTopicSuffix = "-dlt",                          // Topic: order-events-dlt
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
        include = {RuntimeException.class}                 // Retry only on RuntimeException
)
@KafkaListener(topics = "order-events", groupId = "order-events-retry-dlt")
public void handleOrderEventWithRetry(OrderEvent event, ...) {
    // Process event - if it throws, retry kicks in
}

@DltHandler
public void handleDlt(OrderEvent event, 
                      @Header(KafkaHeaders.EXCEPTION_MESSAGE) String exceptionMessage) {
    log.error("Message sent to DLT | orderId={} | reason={}", 
              event.getOrderId(), exceptionMessage);
    // Alert ops team, store for review, etc.
}
```

### Retry Flow with Backoff

```
Attempt 1: Immediate
    ↓ FAIL
Attempt 2: Wait 1000ms (1s)
    ↓ FAIL  
Attempt 3: Wait 2000ms (2s, multiplier=2.0)
    ↓ FAIL
→ Send to DLT
```

### Hands-On Exercise

1. Recreate Kafka topics to include DLT:
   ```bash
   docker-compose down
   docker-compose up -d zookeeper kafka kafka-init kafka-ui
   ```

2. Verify DLT topic exists in Kafka UI (http://localhost:8087):
   - Topics → `order-events-dlt`

3. Enable simulated failures in `OrderEventListener.java`:
   ```java
   // Uncomment this block:
   if (event.getOrderId() % 5 == 0) {
       throw new RuntimeException("Simulated failure for orderId=" + event.getOrderId());
   }
   ```

4. Place 10 orders and observe:
   - Orders 1-4, 6-9: Processed successfully
   - Order 5, 10: Retried 3 times, then sent to DLT

5. Check logs:
   ```
   [Kafka-Retry] Processing OrderPlacedEvent | orderId=5
   [Kafka-Retry] Processing OrderPlacedEvent | orderId=5  (retry 1)
   [Kafka-Retry] Processing OrderPlacedEvent | orderId=5  (retry 2)
   [Kafka-DLT] Message sent to DLT | orderId=5 | reason=Simulated failure
   ```

6. View failed messages in Kafka UI:
   - Topics → `order-events-dlt` → Messages

## Phase 9: Retry Logic & Configuration

### Concept

Kafka retry happens at two levels:
1. **Producer retries**: When sending messages fails (network issues, broker unavailable)
2. **Consumer retries**: When processing messages fails (business logic errors)

### Producer Retry Configuration

In `order-service.properties`:

```properties
# Producer Retry Settings
spring.kafka.producer.retries=3                                    # Max send attempts
spring.kafka.producer.properties.retry.backoff.ms=1000             # Wait between retries
spring.kafka.producer.acks=all                                     # Wait for all replicas
spring.kafka.producer.properties.enable.idempotence=true           # Prevent duplicates
spring.kafka.producer.properties.max.in.flight.requests.per.connection=5
```

| Property | Purpose |
|----------|---------|
| `retries` | Number of times to retry a failed send |
| `retry.backoff.ms` | Milliseconds to wait between retries |
| `acks=all` | Wait for all in-sync replicas to acknowledge |
| `enable.idempotence=true` | Kafka deduplicates on retry (prevents double-send) |

### Consumer Retry Configuration

**Option 1: Via Properties** (global defaults)

```properties
spring.kafka.retry.topic.enabled=true
spring.kafka.retry.topic.attempts=3
spring.kafka.retry.topic.delay=1000
spring.kafka.retry.topic.multiplier=2.0
spring.kafka.retry.topic.max-delay=10000
```

**Option 2: Via Annotation** (per-listener)

```java
@RetryableTopic(
        attempts = "3",
        backoff = @Backoff(delay = 1000, multiplier = 2.0, maxDelay = 10000),
        include = {RuntimeException.class}
)
@KafkaListener(topics = "order-events", groupId = "...")
public void handleEvent(OrderEvent event) { ... }
```

### Backoff Strategies

| Strategy | Pattern | Example |
|----------|---------|---------|
| **Fixed** | Same delay each retry | 1s → 1s → 1s |
| **Exponential** | Delay doubles | 1s → 2s → 4s |
| **Exponential with cap** | Doubles until max | 1s → 2s → 4s → 10s (max) |

Our configuration uses exponential with cap:

```
delay=1000ms, multiplier=2.0, maxDelay=10000ms

Retry 1: Wait 1000ms  (1s)
Retry 2: Wait 2000ms  (2s)
Retry 3: Wait 4000ms  (4s)
Retry 4: Wait 8000ms  (8s)
Retry 5: Wait 10000ms (10s, capped)
```

### Which Exceptions to Retry?

```java
@RetryableTopic(
        include = {RuntimeException.class, TimeoutException.class},  // Retry these
        exclude = {ValidationException.class}                        // Don't retry these
)
```

| Retry | Don't Retry |
|-------|-------------|
| Network timeouts | Validation errors |
| Database connection issues | Business rule violations |
| External service unavailable | Invalid data format |
| Transient failures | Permanent failures |

### Hands-On Exercise

1. Check the updated properties in `config-repo/order-service.properties`

2. Stop Kafka temporarily to trigger producer retries:
   ```bash
   docker stop kafka
   # Try placing an order
   # Watch for retry logs in order-service
   docker start kafka
   ```

3. Observe producer retry behavior:
   ```
   Failed to publish event: Timeout expired while awaiting...
   Retrying... (attempt 2 of 3)
   ```

4. Test consumer retries by uncommenting the failure simulation and placing orders

---

## Kafka Concepts Reference

### Quick Reference Table

| Concept | Definition | Where in Codebase |
|---------|------------|-------------------|
| **Broker** | Kafka server that stores messages | `docker-compose.yml` (kafka service) |
| **Topic** | Named channel for messages | `docker-compose.yml` (kafka-init), `OrderEventProducer.TOPIC_ORDER_EVENTS` |
| **Partition** | Ordered, immutable log within a topic | `docker-compose.yml` (`--partitions 3`) |
| **Offset** | Position of a message within a partition | `@Header(KafkaHeaders.OFFSET)` in listeners |
| **Producer** | Publishes messages to topics | `OrderEventProducer.java` |
| **Consumer** | Reads messages from topics | `OrderEventListener.java` |
| **Consumer Group** | Logical grouping of consumers | `groupId` in `@KafkaListener` and properties |
| **Partition Key** | Determines which partition receives message | `kafkaTemplate.send(topic, key, event)` |
| **Acknowledgment** | Confirms message processed | `Acknowledgment.acknowledge()` |
| **Dead Letter Topic** | Stores messages that failed processing | `order-events-dlt` topic, `@DltHandler` |
| **Rebalancing** | Redistribution of partitions when consumers change | Automatic, handled by Kafka |

### Configuration Files Summary

| File | Purpose |
|------|---------|
| `docker-compose.yml` | Kafka broker setup, topic creation |
| `config-repo/order-service.properties` | Producer/consumer config, serializers, retries |
| `OrderEventProducer.java` | Publishing events with keys |
| `OrderEventListener.java` | Consuming events with different patterns |
| `KafkaConfig.java` | Custom listener container factories |

### Code Patterns

#### Publishing a Message

```java
kafkaTemplate.send(topic, key, event)
         ↓       ↓     ↓      ↓
     template  topic  key   payload
```

#### Consuming a Message

```java
@KafkaListener(topics = "...", groupId = "...")
public void handle(Event event,
                   @Header(RECEIVED_PARTITION) int partition,
                   @Header(OFFSET) long offset) { }
```

#### With Manual Acknowledgment

```java
@KafkaListener(..., containerFactory = "manualAckListenerContainerFactory")
public void handle(Event event, Acknowledgment ack) {
    process(event);
    ack.acknowledge();
}
```

#### With Retry and DLT

```java
@RetryableTopic(attempts = "3", backoff = @Backoff(delay = 1000, multiplier = 2.0))
@KafkaListener(...)
public void handle(Event event) { }

@DltHandler
public void handleDlt(Event event) { }
```

### Glossary

| Term | Meaning |
|------|---------|
| **At-least-once** | Message delivered one or more times (default with ack) |
| **At-most-once** | Message delivered zero or one time (fire and forget) |
| **Exactly-once** | Message delivered exactly once (requires transactions) |
| **Backoff** | Increasing delay between retry attempts |
| **Idempotent** | Same operation produces same result (safe to retry) |
| **Poison message** | Message that always fails processing |
| **Rebalance** | Kafka redistributes partitions among consumers |
| **Lag** | Difference between latest offset and consumer offset |

### Learning Path Summary

```
Phase 1: Infrastructure → Understand Kafka, topics, partitions
    ↓
Phase 2: Producer → Send messages with keys
    ↓
Phase 3: Consumer → Receive and process messages
    ↓
Phase 4: Partitioning → Message ordering guarantees
    ↓
Phase 5: Async → Non-blocking publish with callbacks
    ↓
Phase 6: Scaling → Multiple consumers, partition assignment
    ↓
Phase 7: Acknowledgment → Control offset commits
    ↓
Phase 8: DLT → Handle permanent failures
    ↓
Phase 9: Retry → Transient failure recovery
```

### Next Steps (Advanced Topics)

- **Kafka Streams**: Stream processing library
- **Schema Registry**: Avro/Protobuf schemas with versioning  
- **Transactions**: Exactly-once semantics
- **Compacted Topics**: Keep only latest value per key
- **Multi-cluster**: Cross-datacenter replication
