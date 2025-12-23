# 🧪 API Testing Guide - Transaction Concepts

## Quick Start

After starting your Inventory Service, you can test transaction concepts via REST API!

### Base URL

```
http://localhost:8082/api/transaction-demo
```

---

## 📋 Available Endpoints

### 1. Get All Endpoints Info

```bash
curl http://localhost:8082/api/transaction-demo/info
```

---

## 🔄 PROPAGATION Tests

### Test REQUIRED (Default - joins existing transaction)

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/propagation/required?productId=1&quantity=5"
```

### Test REQUIRES_NEW (Creates independent transaction)

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/propagation/requires-new?productId=1&quantity=3"
```

### Test MANDATORY (Must be called within transaction - will fail from HTTP)

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/propagation/mandatory?productId=1&quantity=2"
# Expected: Error! No transaction exists at HTTP level
```

### Test NEVER (Must NOT be in transaction - works fine from HTTP)

```bash
curl "http://localhost:8082/api/transaction-demo/propagation/never?productId=1"
```

---

## 🔒 ISOLATION Tests

### Test READ_UNCOMMITTED

```bash
curl "http://localhost:8082/api/transaction-demo/isolation/read-uncommitted?productId=1"
```

### Test READ_COMMITTED (Most common)

```bash
curl "http://localhost:8082/api/transaction-demo/isolation/read-committed?productId=1"
# Check logs - you'll see multiple reads within same transaction
```

### Test REPEATABLE_READ (MySQL default)

```bash
curl "http://localhost:8082/api/transaction-demo/isolation/repeatable-read?productId=1"
# Guaranteed to see same value on repeated reads
```

### Test SERIALIZABLE (Highest isolation)

```bash
curl "http://localhost:8082/api/transaction-demo/isolation/serializable?productId=1"
```

---

## 🔐 LOCKING Tests

### Test PESSIMISTIC Locking

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/locking/pessimistic?productId=1&quantity=10"
# Row is locked immediately, others must wait
```

### Test OPTIMISTIC Locking

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/locking/optimistic?productId=1&quantity=5"
# No lock, but version check on update
```

### Test Lost Update Problem

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/locking/demonstrate-lost-update?productId=1&quantity=3"
# Shows what happens WITHOUT proper locking
```

---

## 🎯 Advanced Scenarios

### Test Nested Transactions

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/scenario/nested-transaction?productId=1&quantity=5"
# Outer transaction with REQUIRES_NEW inner transaction
```

---

## 🔥 Simulate Race Conditions

### Scenario 1: Multiple Users Buying Same Item (Pessimistic)

Open multiple terminals and run simultaneously:

**Terminal 1:**

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/locking/pessimistic?productId=1&quantity=20"
```

**Terminal 2 (run immediately after):**

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/locking/pessimistic?productId=1&quantity=15"
```

**Terminal 3 (run immediately after):**

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/locking/pessimistic?productId=1&quantity=10"
```

**What to observe:**

- Check application logs
- Second and third requests WAIT for first to complete
- Executes sequentially, not concurrently
- No over-selling!

---

### Scenario 2: Multiple Users with Optimistic Locking

**Terminal 1:**

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/locking/optimistic?productId=1&quantity=10"
```

**Terminal 2 (run immediately):**

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/locking/optimistic?productId=1&quantity=10"
```

**What to observe:**

- One succeeds, one likely fails with version conflict
- Both can read simultaneously
- But only first to save wins!

---

### Scenario 3: Lost Update (What NOT to do!)

**Terminal 1:**

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/locking/demonstrate-lost-update?productId=1&quantity=10"
```

**Terminal 2 (run immediately):**

```bash
curl -X POST "http://localhost:8082/api/transaction-demo/locking/demonstrate-lost-update?productId=1&quantity=10"
```

**What to observe:**

- Both updates succeed
- But one might overwrite the other!
- Final value might not reflect both changes
- This is why proper locking is essential!

---

## 🧪 Using Postman

### Import Collection

Create a Postman collection with these requests:

1. **Propagation Tests** folder

   - REQUIRED
   - REQUIRES_NEW
   - MANDATORY
   - NEVER

2. **Isolation Tests** folder

   - READ_UNCOMMITTED
   - READ_COMMITTED
   - REPEATABLE_READ
   - SERIALIZABLE

3. **Locking Tests** folder

   - Pessimistic
   - Optimistic
   - Lost Update Demo

4. **Race Condition Tests** folder
   - Use Postman's Runner to send concurrent requests!

---

## 📊 Using Apache Bench (Stress Testing)

### Install Apache Bench

```bash
# Windows (with Apache)
# Already included if you have Apache installed

# Or use via WSL
wsl
sudo apt install apache2-utils
```

### Stress Test: 100 Concurrent Requests

```bash
# Pessimistic locking - should handle gracefully
ab -n 100 -c 10 -p post.txt -T "application/x-www-form-urlencoded" \
  "http://localhost:8082/api/transaction-demo/locking/pessimistic?productId=1&quantity=1"

# Optimistic locking - will have some conflicts
ab -n 100 -c 10 -p post.txt -T "application/x-www-form-urlencoded" \
  "http://localhost:8082/api/transaction-demo/locking/optimistic?productId=1&quantity=1"
```

**create post.txt:**

```
productId=1&quantity=1
```

---

## 📝 What to Watch in Logs

When you make API calls, check your application logs for:

```
=== PESSIMISTIC LOCKING: Locks row immediately ===
Row locked! Other transactions are waiting...
Update complete, lock will be released on commit
```

```
=== OPTIMISTIC LOCKING: No lock on read, version check on update ===
Read inventory (version: 5), no lock
Update successful! New version: 6
```

```
⚠️ OPTIMISTIC LOCK FAILURE: Someone else updated this row!
```

---

## 🎯 Learning Exercises

### Exercise 1: Compare Performance

```bash
# Time pessimistic locking
time curl -X POST "http://localhost:8082/api/transaction-demo/locking/pessimistic?productId=1&quantity=1"

# Time optimistic locking
time curl -X POST "http://localhost:8082/api/transaction-demo/locking/optimistic?productId=1&quantity=1"

# Which is faster? Why?
```

### Exercise 2: Find the Race Condition

```bash
# Reset inventory to 100
# Run 10 concurrent lost-update requests
# Check final inventory - is it 0? Or something else?
```

### Exercise 3: Deadlock Detection

```bash
# This requires running the integration test
# MySQL will detect and break the deadlock
mvn test -Dtest=TransactionDemoIntegrationTest#testDeadlock
```

---

## 🔍 Monitoring Database

### Check Current Locks (MySQL)

```sql
-- See current transactions
SELECT * FROM information_schema.innodb_trx;

-- See current locks
SELECT * FROM performance_schema.data_locks;

-- See waiting locks
SELECT * FROM performance_schema.data_lock_waits;
```

### Check Inventory State

```sql
-- Regular inventory (pessimistic locking)
SELECT * FROM inventory WHERE product_id = 1;

-- Optimistic inventory (with version)
SELECT * FROM optimistic_inventory WHERE product_id = 1;
```

---

## 💡 Tips

1. **Run one endpoint at a time** - Easier to understand logs
2. **Use multiple terminals** - Simulate concurrent users
3. **Watch the logs** - They tell you exactly what's happening
4. **Check the database** - See the data change in real-time
5. **Experiment!** - Try different combinations

---

## 🚨 Troubleshooting

### API returns 404

- Make sure service is running: `mvn spring-boot:run`
- Check port: Should be 8082 (or your configured port)

### Database errors

- Run migrations: `mvn flyway:migrate`
- Check if products exist: `SELECT * FROM products;`

### No logs appearing

- Check application.properties logging level
- Make sure you're watching the right terminal

---

## 🎓 Next Steps

After testing via API:

1. Run the integration tests for deeper scenarios
2. Modify the service code to experiment
3. Add your own demo methods
4. Try with your real business logic!

Happy Testing! 🚀
