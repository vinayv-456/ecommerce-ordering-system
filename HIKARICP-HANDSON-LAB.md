# HikariCP Hands-On Lab

A practical lab for learning connection pooling using your Inventory service. Run exercises locally to see pool exhaustion, tuning effects, and metrics in real time.

---

## Prerequisites

- Docker Compose (or at least Inventory + MySQL + Config Server + Eureka + Auth running)
- [k6](https://k6.io/docs/getting-started/installation/) installed
- A registered user for load tests (e.g. `loadtest@example.com` / `LoadTest123!`)

---

## Quick Reference: HikariCP Properties

| Property | Default | Meaning |
|----------|---------|---------|
| `spring.datasource.hikari.maximum-pool-size` | 10 | Max connections in pool |
| `spring.datasource.hikari.minimum-idle` | 10 | Min idle connections kept |
| `spring.datasource.hikari.connection-timeout` | 30000 | Max wait (ms) for connection |
| `spring.datasource.hikari.max-lifetime` | 1800000 | Recycle connection after 30 min |

---

## Exercise 1: Observe HikariCP Metrics (≈15 min)

**Goal:** Confirm metrics exist and watch them change under load.

### Steps

1. Start the system (e.g. `docker-compose up -d` or run Inventory + deps).

2. **List HikariCP metrics:**
   ```bash
   curl -s http://localhost:8083/actuator/metrics | jq '.names[] | select(contains("hikaricp"))'
   ```
   Or open: `http://localhost:8083/actuator/metrics`

3. **Check specific metrics:**
   ```bash
   curl -s http://localhost:8083/actuator/metrics/hikaricp.connections.active
   curl -s http://localhost:8083/actuator/metrics/hikaricp.connections.idle
   curl -s http://localhost:8083/actuator/metrics/hikaricp.connections.max
   curl -s http://localhost:8083/actuator/metrics/hikaricp.connections.pending
   ```

4. **Use the pool-status endpoint** (custom controller):
   ```bash
   curl -s http://localhost:8083/actuator/pool-status
   ```

5. Generate traffic (browse products in the app, or run `k6 run load-testing/baseline.js` for 30 seconds), then re-run the curls. You should see `active` go up and `idle` go down while under load.

---

## Exercise 2: Intentionally Exhaust the Pool (≈30 min)

**Goal:** See connection timeouts and saturation when the pool is too small.

### Step 1: Shrink the pool

Add to `config-repo/inventory-service-local.properties`:

```properties
# Lab: small pool to force exhaustion
spring.datasource.hikari.maximum-pool-size=3
spring.datasource.hikari.minimum-idle=1
spring.datasource.hikari.connection-timeout=5000
```

Restart the Inventory service (or config refresh if using Spring Cloud Config).

### Step 2: Run the pool-exhaustion load test

```bash
cd load-testing
k6 run pool-exhaustion.js
```

### Step 3: Watch metrics while the test runs

In another terminal:

```bash
# Every 1 second, show pool status
watch -n 1 'curl -s http://localhost:8083/actuator/pool-status'
```

Or:

```bash
while true; do curl -s http://localhost:8083/actuator/pool-status | jq .; sleep 1; done
```

### What you should see

- `active` = 3 (hits max)
- `threadsAwaiting` > 0 (threads waiting for connections)
- Connection timeout errors in Inventory logs
- Increasing latency and some failed requests in k6

---

## Exercise 3: Compare Pool Sizes (≈1 hour)

**Goal:** Compare behavior with different pool sizes under the same load.

### Setup

Use the same k6 script for all runs (e.g. `load-testing/ramp-up.js` or `pool-exhaustion.js` with lower VUs). Record for each run:

- p95 / p99 latency
- Error rate
- `active` vs `max` during peak

### Run A: Very small pool (exhaustion)

```properties
spring.datasource.hikari.maximum-pool-size=3
spring.datasource.hikari.minimum-idle=1
```

Expected: High latency, timeouts, pool saturated.

### Run B: Default pool

Remove or comment out the lab overrides (or set):

```properties
spring.datasource.hikari.maximum-pool-size=10
spring.datasource.hikari.minimum-idle=10
```

Expected: Baseline performance.

### Run C: Larger pool

```properties
spring.datasource.hikari.maximum-pool-size=20
spring.datasource.hikari.minimum-idle=5
```

Expected: On t3.micro, DB may degrade; on beefier DB, may improve. Use metrics to decide.

---

## Exercise 4: Slow Query Simulation (≈20 min)

**Goal:** See how slow queries fill the pool quickly.

1. Add a temporary slow endpoint, or use `SELECT SLEEP(2)` in a query.
2. Set `maximum-pool-size=5`.
3. Run 20+ concurrent requests.

You should see:

- Pool fills in a few seconds
- `pending` grows
- Latency increases sharply

---

## Exercise 5: Little's Law Sanity Check

**Goal:** Connect math to observed behavior.

1. From k6: note **λ** (requests/sec) and average **W** (response time in seconds).
2. Compute **L = λ × W** (concurrent in-flight requests).
3. Compare **L** with `maximum-pool-size`:
   - If L >> pool size → expect saturation.
   - If L ≤ pool size → pool should handle load.

Example: λ = 50 req/s, W = 0.2 s → L = 10. With pool = 10, you're at the limit; with pool = 3, you will saturate.

---

## Lab Config Profiles (Optional)

A lab profile is provided: `config-repo/inventory-service-lab.properties`.

To use it:

1. Run Inventory with: `--spring.profiles.active=local,lab`
2. Or set env: `SPRING_PROFILES_ACTIVE=local,lab`

---

## Useful Metrics Cheat Sheet

| Metric | Meaning |
|--------|---------|
| `hikaricp.connections.active` | Connections currently in use |
| `hikaricp.connections.idle` | Idle connections in pool |
| `hikaricp.connections.pending` | Threads waiting for a connection |
| `hikaricp.connections.max` | Maximum pool size |
| `threadsAwaiting` (pool-status) | Same as pending |

Saturation: `active == max` and `pending > 0` for sustained periods.

---

## Target URLs for Load Tests

| Scenario | BASE_URL | Notes |
|----------|----------|-------|
| Full stack (gateway) | `http://localhost:8080` | Realistic path |
| Direct to Inventory | `http://localhost:8083` | Requires valid JWT (login via gateway first) |
| ECS/ALB | `http://your-alb-dns` | Production-like |

Example:

```bash
k6 run -e BASE_URL=http://localhost:8080 -e AUTH_EMAIL=loadtest@example.com -e AUTH_PASSWORD=LoadTest123! load-testing/pool-exhaustion.js
```

---

## Next Steps

- [HikariCP README](https://github.com/brettwooldridge/HikariCP) — configuration and rationale
- [Spring Boot DataSource](https://docs.spring.io/spring-boot/docs/current/reference/html/application-properties.html#application-properties.data.spring.datasource.hikari) — `spring.datasource.hikari.*` properties
- Use `LOAD-TESTING-PLAN.md` for broader load and stress testing
