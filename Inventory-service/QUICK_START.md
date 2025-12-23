# ⚡ Quick Start Cheat Sheet

## 🚀 Get Started in 5 Minutes

### 1. Run Database Migration

```bash
cd Inventory-service
mvn spring-boot:run
# Migration runs automatically on startup
```

### 2. Run Your First Test

```bash
# Run a single test to see pessimistic locking in action
mvn test -Dtest=TransactionDemoIntegrationTest#testPessimisticLocking

# Watch the logs! 📋
```

### 3. Try an API Endpoint

```bash
# Test pessimistic locking via REST API
curl -X POST "http://localhost:8082/api/transaction-demo/locking/pessimistic?productId=1&quantity=10"

# Check application logs to see the lock in action
```

---

## 📚 File Guide

| File                                  | Purpose                                  |
| ------------------------------------- | ---------------------------------------- |
| `TransactionDemoService.java`         | 15+ demo methods with detailed comments  |
| `TransactionDemoIntegrationTest.java` | Hands-on tests simulating real scenarios |
| `TransactionDemoController.java`      | REST API endpoints for testing           |
| `OptimisticInventory.java`            | Entity showing optimistic locking        |
| `TRANSACTION_LEARNING_GUIDE.md`       | Complete learning path                   |
| `API_TESTING_GUIDE.md`                | REST API testing examples                |
| `VISUAL_GUIDE.md`                     | Visual diagrams and comparisons          |
| `THIS FILE`                           | Quick reference                          |

---

## 🎯 Learning Order

```
START HERE → Propagation (Tests 1-4)
    ↓
Isolation Levels (Tests 10-11)
    ↓
Locking Strategies (Tests 20-22)
    ↓
Race Conditions (Test 30)
    ↓
Experiment with your own scenarios!
```

---

## 🔄 PROPAGATION - 30 Second Summary

| Level             | When Transaction Created       | Use Case                     |
| ----------------- | ------------------------------ | ---------------------------- |
| **REQUIRED**      | Joins existing or creates new  | Default choice               |
| **REQUIRES_NEW**  | Always creates new             | Logging that must persist    |
| **MANDATORY**     | Must exist (throws if not)     | Critical operations          |
| **NEVER**         | Must NOT exist (throws if yes) | Non-transactional operations |
| **SUPPORTS**      | Optional (works either way)    | Flexible methods             |
| **NOT_SUPPORTED** | Suspends if exists             | Performance reads            |

---

## 🔒 ISOLATION - 30 Second Summary

| Level                | Dirty Read | Non-Repeatable Read | Phantom Read | Speed  |
| -------------------- | ---------- | ------------------- | ------------ | ------ |
| **READ_UNCOMMITTED** | ✗ Possible | ✗ Possible          | ✗ Possible   | ⚡⚡⚡ |
| **READ_COMMITTED**   | ✓ No       | ✗ Possible          | ✗ Possible   | ⚡⚡   |
| **REPEATABLE_READ**  | ✓ No       | ✓ No                | ✗ Maybe      | ⚡     |
| **SERIALIZABLE**     | ✓ No       | ✓ No                | ✓ No         | 🐌     |

**MySQL InnoDB Default:** `REPEATABLE_READ`

---

## 🔐 LOCKING - 30 Second Summary

### Pessimistic Locking

```java
// Locks row immediately
@Lock(LockModeType.PESSIMISTIC_WRITE)
Inventory inv = repo.findByProductIdForUpdate(id);
// ↑ Other transactions WAIT here

✅ Use for: Flash sales, limited stock, high contention
❌ Avoid for: Low contention, long transactions (deadlock risk)
```

### Optimistic Locking

```java
// Uses @Version field
@Version
private Long version;

// No lock on read, version check on save
OptimisticInventory inv = repo.findById(id);
repo.save(inv); // Fails if version changed
// ↑ Need retry logic

✅ Use for: User profiles, low contention, better performance
❌ Avoid for: High contention (too many conflicts)
```

---

## 🧪 Quick Test Commands

### Run All Tests

```bash
mvn test -Dtest=TransactionDemoIntegrationTest
```

### Run Specific Tests

```bash
# Propagation
mvn test -Dtest=TransactionDemoIntegrationTest#testPropagationRequired

# Isolation
mvn test -Dtest=TransactionDemoIntegrationTest#testRepeatableReadIsolation

# Locking
mvn test -Dtest=TransactionDemoIntegrationTest#testPessimisticLocking
mvn test -Dtest=TransactionDemoIntegrationTest#testOptimisticLocking

# Race Conditions
mvn test -Dtest=TransactionDemoIntegrationTest#testRaceCondition
```

---

## 🌐 Quick API Commands

### Info Endpoint

```bash
curl http://localhost:8082/api/transaction-demo/info
```

### Propagation Tests

```bash
# REQUIRED
curl -X POST "http://localhost:8082/api/transaction-demo/propagation/required?productId=1&quantity=5"

# REQUIRES_NEW
curl -X POST "http://localhost:8082/api/transaction-demo/propagation/requires-new?productId=1&quantity=3"
```

### Isolation Tests

```bash
# READ_COMMITTED
curl "http://localhost:8082/api/transaction-demo/isolation/read-committed?productId=1"

# REPEATABLE_READ
curl "http://localhost:8082/api/transaction-demo/isolation/repeatable-read?productId=1"
```

### Locking Tests

```bash
# Pessimistic
curl -X POST "http://localhost:8082/api/transaction-demo/locking/pessimistic?productId=1&quantity=10"

# Optimistic
curl -X POST "http://localhost:8082/api/transaction-demo/locking/optimistic?productId=1&quantity=5"

# Lost Update Demo
curl -X POST "http://localhost:8082/api/transaction-demo/locking/demonstrate-lost-update?productId=1&quantity=3"
```

---

## 💡 Code Snippets You Can Copy

### Add Transaction to Your Method

```java
// Basic transaction
@Transactional
public void myMethod() { }

// With specific propagation
@Transactional(propagation = Propagation.REQUIRES_NEW)
public void myMethod() { }

// With specific isolation
@Transactional(isolation = Isolation.REPEATABLE_READ)
public void myMethod() { }

// Combine both
@Transactional(
    propagation = Propagation.REQUIRED,
    isolation = Isolation.REPEATABLE_READ
)
public void myMethod() { }
```

### Pessimistic Locking

```java
// In your repository
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT e FROM Entity e WHERE e.id = :id")
Optional<Entity> findByIdForUpdate(@Param("id") Long id);

// In your service
@Transactional
public void updateWithLock(Long id) {
    Entity entity = repo.findByIdForUpdate(id).orElseThrow();
    entity.setField(newValue);
    repo.save(entity);
}
```

### Optimistic Locking

```java
// In your entity
@Entity
public class MyEntity {
    @Id
    private Long id;

    @Version
    private Long version;  // ← Add this

    // ... other fields
}

// In your service
@Transactional
public boolean updateWithOptimisticLock(Long id) {
    try {
        MyEntity entity = repo.findById(id).orElseThrow();
        entity.setField(newValue);
        repo.save(entity);
        return true;
    } catch (OptimisticLockingFailureException e) {
        // Someone else updated this row
        return false; // Retry or notify user
    }
}
```

### Retry Logic for Optimistic Locking

```java
@Transactional
public void updateWithRetry(Long id, int maxRetries) {
    for (int i = 0; i < maxRetries; i++) {
        try {
            MyEntity entity = repo.findById(id).orElseThrow();
            entity.setField(newValue);
            repo.save(entity);
            return; // Success!
        } catch (OptimisticLockingFailureException e) {
            if (i == maxRetries - 1) {
                throw e; // Give up after max retries
            }
            log.warn("Retry {} due to version conflict", i + 1);
            // Optional: Add small delay
            Thread.sleep(50);
        }
    }
}
```

---

## 🔍 Debug SQL Queries

Add to `application.properties` to see SQL:

```properties
# Show SQL queries
spring.jpa.show-sql=true
spring.jpa.properties.hibernate.format_sql=true

# Show transaction details
logging.level.org.springframework.transaction=DEBUG
logging.level.org.springframework.orm.jpa=DEBUG

# Show locks
logging.level.org.hibernate.SQL=DEBUG
logging.level.org.hibernate.type.descriptor.sql.BasicBinder=TRACE
```

---

## 📊 Monitor Database

### Check Active Transactions

```sql
SELECT * FROM information_schema.innodb_trx;
```

### Check Locks

```sql
SELECT * FROM performance_schema.data_locks;
```

### Check Lock Waits

```sql
SELECT * FROM performance_schema.data_lock_waits;
```

### Check Inventory

```sql
-- Pessimistic inventory
SELECT * FROM inventory WHERE product_id = 1;

-- Optimistic inventory (note the version)
SELECT * FROM optimistic_inventory WHERE product_id = 1;
```

---

## ❓ Quick Troubleshooting

### Problem: Test fails with "Product not found"

**Solution:** Run migration or check if product ID 1 exists

```sql
INSERT INTO products (id, name, description, price, category)
VALUES (1, 'Test Product', 'For testing', 100.0, 'TEST');
```

### Problem: OptimisticLockException

**Answer:** This is expected! It demonstrates optimistic locking

- When two transactions try to update same row
- Second one fails because version changed
- Add retry logic to handle it

### Problem: Tests timeout or hang

**Cause:** Likely a deadlock scenario
**Solution:** MySQL will detect and break deadlock automatically

- Check logs for "Deadlock detected"
- This is a learning opportunity!

### Problem: Can't see logs

**Solution:** Check logging level in application.properties

```properties
logging.level.com.vv456=DEBUG
```

---

## 🎓 Learning Challenges

Try these challenges to test your understanding:

### Challenge 1: Prevent Overselling

```
Scenario: 10 items in stock, 20 users try to buy
Task: Ensure exactly 10 sales, 10 rejections
Which locking strategy? Why?

Answer: Pessimistic locking
- Prevents race conditions
- Guaranteed accurate count
```

### Challenge 2: User Profile Updates

```
Scenario: Users update profile occasionally
Task: Allow concurrent edits, detect conflicts
Which locking strategy? Why?

Answer: Optimistic locking
- Low contention
- Better performance
- Rare conflicts
```

### Challenge 3: Financial Report

```
Scenario: Generate report from multiple tables
Task: Ensure consistent data across tables
Which isolation level? Why?

Answer: REPEATABLE_READ or SERIALIZABLE
- Consistent view
- No phantom reads in calculations
```

---

## 📖 Further Reading

After mastering the basics:

1. Research MVCC (Multi-Version Concurrency Control)
2. Study deadlock detection algorithms
3. Learn about database indexes and locking
4. Explore distributed transactions (2PC, Saga pattern)
5. Read about eventual consistency

---

## 🎯 Remember

- **No perfect solution** - choose based on your scenario
- **Read the logs** - they teach you what's happening
- **Experiment** - break things, learn why
- **Start simple** - master basics before advanced topics
- **Have fun!** - This is powerful stuff! 🚀

---

## 📞 Quick Links

- [TRANSACTION_LEARNING_GUIDE.md](TRANSACTION_LEARNING_GUIDE.md) - Full learning path
- [API_TESTING_GUIDE.md](API_TESTING_GUIDE.md) - API examples
- [VISUAL_GUIDE.md](VISUAL_GUIDE.md) - Visual diagrams

---

**Ready? Start with Test 1 and see what happens!** 🎓✨
