# 🎓 Transaction Concepts - Hands-On Learning Guide

## 📚 What You've Got

I've set up a complete hands-on learning environment for transaction concepts in your Inventory Service. Here's what's been created:

### 📁 New Files Created

1. **`OptimisticInventory.java`** - Entity demonstrating optimistic locking with `@Version`
2. **`OptimisticInventoryRepository.java`** - Repository for optimistic inventory
3. **`TransactionDemoService.java`** - Service with 15+ demo methods showing all concepts
4. **`TransactionDemoIntegrationTest.java`** - Comprehensive tests simulating real scenarios
5. **`V4__create_optimistic_inventory_table.sql`** - Database migration

---

## 🚀 How to Start Learning

### Step 1: Run the Database Migration

```bash
cd Inventory-service
mvn flyway:migrate
# Or just start the application - it will run automatically
```

### Step 2: Run Individual Tests

Open `TransactionDemoIntegrationTest.java` and run tests one by one:

```bash
# Run all tests
mvn test -Dtest=TransactionDemoIntegrationTest

# Run specific test
mvn test -Dtest=TransactionDemoIntegrationTest#testPessimisticLocking
```

**👉 TIP:** Run each test individually and READ THE LOGS carefully!

---

## 📖 Learning Path

### Level 1: PROPAGATION (How transactions are created/reused)

**Start with these tests:**

1. ✅ Test 1: `REQUIRED` - Most common, joins existing transaction
2. ✅ Test 2: `REQUIRES_NEW` - Creates independent transaction (great for logging)
3. ✅ Test 3: `MANDATORY` - Must be called within transaction
4. ✅ Test 4: `NEVER` - Must NOT be called within transaction

**What to observe:**

- When new transactions are created
- When transactions are shared
- What happens on rollback

**Try this:**

- Open `TransactionDemoService.java`
- Find `outerTransaction` and `innerTransactionRequiresNew`
- Run and see how they interact!

---

### Level 2: ISOLATION (What data transactions can see)

**Start with these tests:**

1. ✅ Test 10: `READ_COMMITTED` - Can see different values on repeated reads
2. ✅ Test 11: `REPEATABLE_READ` - Same value guaranteed within transaction

**What to observe:**

- **Non-repeatable reads** - Reading same row twice returns different values
- **Snapshots** - MySQL creates snapshot for REPEATABLE_READ
- **Performance vs Safety** trade-off

**Try this:**

- Run Test 10 and watch two threads reading same data
- One thread updates, see if other sees the change
- Compare with Test 11 behavior

---

### Level 3: LOCKING (How to prevent conflicts)

**Start with these tests:**

1. ✅ Test 20: **Pessimistic Locking** - Locks row immediately, others wait
2. ✅ Test 21: **Optimistic Locking** - No lock, but version check on update
3. ✅ Test 22: **Lost Update Problem** - What happens without proper locking

**What to observe:**

- **Pessimistic:** Second thread WAITS for first to complete
- **Optimistic:** Both read simultaneously, second update FAILS
- **Lost Update:** Both updates succeed, but one overwrites the other

**Key Differences:**

```java
// PESSIMISTIC - Locks immediately
Inventory inv = repo.findByProductIdForUpdate(id); // 🔒 Row locked here
Thread.sleep(1000); // Other threads WAIT
inv.setQuantity(newQty);
repo.save(inv); // Lock released on commit

// OPTIMISTIC - No lock until save
OptimisticInventory inv = repo.findById(id); // ✅ No lock
Thread.sleep(1000); // Other threads can also read/update
inv.setQuantity(newQty);
repo.save(inv); // ⚠️ Fails if version changed (need to retry)
```

---

### Level 4: RACE CONDITIONS

**Start with this test:**

1. ✅ Test 30: **100 Concurrent Purchases** - Real-world scenario!

**What to observe:**

- 100 threads trying to buy items simultaneously
- Without proper locking: Over-selling or lost updates
- With pessimistic locking: Exactly right amount sold

**This simulates:**

- Black Friday sales
- Limited stock items
- Concert ticket sales
- Flash sales

---

## 🎯 Practice Exercises

### Exercise 1: Break the Optimistic Locking

```java
// In TransactionDemoIntegrationTest, modify Test 21:
// Increase sleep time to make conflicts more likely
Thread.sleep(500); // Instead of 100ms

// Question: How many failures do you see now?
```

### Exercise 2: Create a Deadlock

```java
// Uncomment the deadlock test (I'll create it)
// Run two transactions locking resources in opposite order
// See MySQL detect and break the deadlock
```

### Exercise 3: Compare Isolation Levels

```java
// Try changing @Transactional(isolation = Isolation.READ_COMMITTED)
// to different levels and observe behavior
```

### Exercise 4: Optimistic with Retry Logic

```java
// Create a method that retries optimistic lock failures:
@Transactional
public void optimisticWithRetry(Long productId, Integer qty) {
    int maxRetries = 3;
    for (int i = 0; i < maxRetries; i++) {
        try {
            return optimisticLockingExample(productId, qty);
        } catch (OptimisticLockingFailureException e) {
            if (i == maxRetries - 1) throw e;
            log.warn("Retry {} due to version conflict", i + 1);
        }
    }
}
```

---

## 📊 Quick Reference Guide

### When to Use What?

| Scenario                       | Use                     | Why                                         |
| ------------------------------ | ----------------------- | ------------------------------------------- |
| **Flash sales, limited stock** | Pessimistic Write Lock  | Prevent over-selling                        |
| **User profile updates**       | Optimistic Locking      | Low contention, good performance            |
| **Audit logging**              | REQUIRES_NEW            | Logs persist even if main transaction fails |
| **Read-only reports**          | READ_COMMITTED or lower | Better performance                          |
| **Financial transactions**     | SERIALIZABLE            | Highest data consistency                    |
| **Cart reservation**           | Pessimistic Lock        | Real-time inventory accuracy                |

### Propagation Cheat Sheet

| Propagation     | Behavior                    | Common Use Case              |
| --------------- | --------------------------- | ---------------------------- |
| `REQUIRED`      | Join existing or create new | Default, most methods        |
| `REQUIRES_NEW`  | Always new transaction      | Logging, auditing            |
| `MANDATORY`     | Must have transaction       | Critical operations          |
| `SUPPORTS`      | Optional transaction        | Flexible read operations     |
| `NOT_SUPPORTED` | No transaction              | Performance-critical reads   |
| `NEVER`         | Must NOT have transaction   | Non-transactional operations |

### Isolation Cheat Sheet

| Isolation          | Dirty Read | Non-Repeatable Read | Phantom Read | Speed          |
| ------------------ | ---------- | ------------------- | ------------ | -------------- |
| `READ_UNCOMMITTED` | ✗ Yes      | ✗ Yes               | ✗ Yes        | ⚡⚡⚡ Fastest |
| `READ_COMMITTED`   | ✓ No       | ✗ Yes               | ✗ Yes        | ⚡⚡ Fast      |
| `REPEATABLE_READ`  | ✓ No       | ✓ No                | ✗ Maybe      | ⚡ Medium      |
| `SERIALIZABLE`     | ✓ No       | ✓ No                | ✓ No         | 🐌 Slowest     |

---

## 🔍 Understanding the Logs

When you run tests, you'll see logs like:

```
=== PESSIMISTIC LOCKING: Locks row immediately ===
Thread 1: Got lock on Product 1
Thread 2: Waiting for lock... (blocked)
Thread 1: Update complete, releasing lock
Thread 2: Now got the lock!
```

**Key things to look for:**

- 🔒 **"Locks row"** - Pessimistic lock acquired
- ⏳ **"Waiting"** - Thread is blocked
- ⚠️ **"OPTIMISTIC LOCK FAILURE"** - Version conflict
- ✅ **"Update successful"** - Transaction committed
- 🔄 **"Creating new transaction"** - REQUIRES_NEW in action

---

## 🎪 Real-World Scenarios to Try

### Scenario 1: Shopping Cart Checkout

```java
// Multiple users checking out items from cart
// Question: Which locking strategy?
// Answer: Pessimistic - prevents over-selling
```

### Scenario 2: User Profile Update

```java
// User updates their profile occasionally
// Question: Which locking strategy?
// Answer: Optimistic - low contention
```

### Scenario 3: Order Processing with Payment

```java
// Order service calls Inventory (reduce stock)
// Then calls Payment service
// Question: What if payment fails?
// Answer: Need transaction rollback!
```

---

## 🐛 Common Mistakes to Avoid

### ❌ Mistake 1: Forgetting @Transactional

```java
// Without @Transactional, no transaction context!
public void updateInventory() {
    // This won't work as expected
}
```

### ❌ Mistake 2: Catching exceptions inside @Transactional

```java
@Transactional
public void badMethod() {
    try {
        // Do something
    } catch (Exception e) {
        // Swallowing exception - transaction won't rollback!
    }
}
```

### ❌ Mistake 3: Using optimistic locking with high contention

```java
// 1000 users buying same item = many version conflicts
// Use pessimistic locking instead!
```

---

## 📚 Next Steps

1. **Start Simple:** Run tests 1-4 (Propagation basics)
2. **Move to Isolation:** Run tests 10-11, observe the differences
3. **Master Locking:** Run tests 20-22, understand when to use each
4. **Stress Test:** Run test 30 (100 concurrent users)
5. **Experiment:** Modify the code, break things, learn!

---

## 💡 Pro Tips

1. **Always read the logs** - They tell you exactly what's happening
2. **Run tests individually** - Don't run all at once, you'll miss details
3. **Experiment** - Change isolation levels, add sleeps, see what happens
4. **Use debugger** - Set breakpoints in TransactionDemoService
5. **Check the database** - Use MySQL Workbench to see locks in real-time

---

## 🤔 Questions to Ask Yourself

After each test:

- ✅ What transaction was created?
- ✅ When was data visible to other threads?
- ✅ What happened on failure?
- ✅ Which approach is better for this scenario?

---

## 🎓 You're Ready!

Start with **Test 1** and work your way through. Each test builds on previous concepts.

**Remember:** The goal is to understand, not memorize. Run the tests, read the logs, and experiment!

---

## 📞 Need Help?

If something doesn't work:

1. Check logs carefully
2. Verify database migration ran (V4 migration)
3. Make sure you're using `local` profile
4. Try running tests one at a time

Happy Learning! 🚀
