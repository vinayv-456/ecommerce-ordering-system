# Kafka Hands-On Learning

Phases 1–3 of the Kafka learning plan are implemented. This guide helps you run and verify each concept.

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

## Next: Phases 4–5

- **Phase 4**: Consumer groups – run 2 order-service instances in the same group (load balancing) vs different groups (fan-out).
- **Phase 5**: Replication – add a second broker and increase replication factor.
