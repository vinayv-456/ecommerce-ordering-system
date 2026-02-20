# Load & Scaling Test Plan — Ecommerce Ordering System

This is a **concrete, runnable plan** for your microservices (API Gateway → Cart, Inventory, Order, Payment, Auth) on **ECS**. Goal: see how the system behaves under traffic and what breaks first.

---

## What You’re Testing

| Question | Test type | What you observe |
|----------|-----------|-------------------|
| Can it handle expected traffic? | **Load** | Latency, errors, stable pods |
| When does it break? | **Stress** | Breaking point, failure mode |
| Sudden traffic (flash sale)? | **Spike** | Scaling lag, 5xx, recovery |
| Long run (leaks, exhaustion)? | **Soak** | Memory, GC, gradual slowdown |
| Does it recover? | **Chaos** | Restart time, traffic reroute |

---

## Pre-requisites (Do Once)

### 1. System state

- [ ] App deployed (CloudFormation or Terraform)
- [ ] ALB in front of ECS services
- [ ] Real DBs (RDS) connected
- [ ] (Optional) Auto-scaling configured on ECS services

### 2. Monitoring (essential)

Without metrics, load testing is blind. Have visibility into:

- **ALB**: request count, latency, 4xx/5xx
- **ECS**: CPU/memory per service, task count
- **RDS**: connections, CPU, slow queries
- **App**: response times (e.g. Spring Boot Actuator / Prometheus if you add it)

**Where to look:** AWS Console → CloudWatch (ALB, ECS, RDS), and any Grafana/dashboards you use.

---

## APIs to Test (Your Stack)

Pick **one critical path** first, then expand.

### Phase 1 — Single service (find code/DB issues)

| API | Service | Why |
|-----|---------|-----|
| `GET /api/products` or `GET /api/products/{id}` | Inventory | Read-heavy, simple, good baseline |
| `GET /api/products/{id}/inventory` | Inventory | Hits DB, good for connection/lock behaviour |
| `POST /api/inventory/check` | Inventory | Concurrency-sensitive (you already have Java concurrency tests) |

### Phase 2 — Through API Gateway (real path)

Same endpoints, but via **API Gateway base URL** (e.g. `https://<your-alb-dns>/api/...`). This adds:

- Gateway latency and limits
- Discovery (Eureka) and routing

### Phase 3 — Critical business flow

| Flow | Steps | Why |
|------|--------|-----|
| **Browse → Reserve** | GET products → POST reserve (or check-and-reserve) | Simulates cart/checkout start |
| **Order creation** | POST order (triggers SAGA: inventory → payment → order) | Full path, DB + external calls |

Start with **read-only** (GET products, GET order), then add **write** (reserve, create order).

---

## Step-by-Step Execution

### Step 0: Get your base URL

- **Local:** `http://localhost:8080` (or the port your gateway runs on)
- **Deployed:** ALB URL from CloudFormation/Terraform output, e.g.  
  `https://ecommerce-alb-xxxx.elb.amazonaws.com`

Set it when running scripts (see `load-testing/`):

```bash
export BASE_URL="https://your-alb-dns"
```

---

### Step 1: Baseline (no stress)

**Goal:** Know “normal” behaviour.

- **Tool:** k6 (or JMeter/Locust)
- **Scenario:** 10–20 virtual users, 5 minutes, one read API (e.g. `GET /api/products`)
- **Observe:** Avg and p95 latency, 0% errors, CPU/memory, task count

Record in a table (example):

| Load      | Avg latency | p95  | Error % | Tasks (e.g. inventory) |
|-----------|-------------|------|---------|-------------------------|
| 10 users  | 80 ms       | 120  | 0%      | 2                       |

This is your **baseline**.

---

### Step 2: Concurrency ramp-up (scaling behaviour)

**Goal:** See how latency and scaling change as concurrency grows.

- **Scenario:** Same API, ramp users over time, e.g.  
  - 1 min → 50 users  
  - 1 min → 100 users  
  - 1 min → 200 users  
  - 1 min → 400 users  

- **Observe:**
  - When does p95 latency start to climb?
  - When do new ECS tasks start (if auto-scaling is on)?
  - Any 5xx or timeouts?

Use the provided **ramp-up** k6 script; adjust stages to match your expected load.

---

### Step 3: Spike (flash-sale style)

**Goal:** Sudden traffic — does scaling/reactivity hold?

- **Scenario:** 50 → 1000 users in ~10 seconds, hold 2–3 minutes.
- **Observe:**
  - Do you get a short burst of 5xx?
  - How long until latency recovers?
  - Do tasks scale up in time?

Use the **spike** k6 script.

---

### Step 4: Stress (find breaking point)

**Goal:** Intentionally push until errors or unacceptable latency.

- **Scenario:** Gradually increase users (e.g. 500 → 1000 → 2000) until:
  - Error rate > ~5%, or
  - p95 latency above your target (e.g. > 2 s)

- **Observe:**
  - What fails first: app CPU, memory, DB connections, or gateway?
  - Does the system degrade gradually or crash?

Use the **stress** k6 script; tune max VUs to your environment.

---

### Step 5: Soak (long run)

**Goal:** Memory leaks, connection exhaustion, GC pressure.

- **Scenario:** Moderate load (e.g. 100–300 users) for 1–2 hours.
- **Observe:**
  - Memory growth over time
  - Latency trend (slow creep?)
  - DB connection count

---

### Step 6: Failure & recovery (optional)

**Goal:** Prove self-healing.

- **Actions:** In ECS, stop one task (or scale down to 1 and kill it).
- **Observe:**
  - Time to replace task and resume serving
  - Whether ALB stops sending traffic to the failed task
  - Any brief spike in errors or latency

---

## Results Table (template)

Fill this as you run tests:

| Test       | Load (users) | Duration | Avg latency | p95  | Error % | Tasks (svc) | DB conns | Notes        |
|------------|--------------|----------|-------------|------|---------|-------------|----------|--------------|
| Baseline   | 10           | 5 min    |             |      |         |             |          |              |
| Ramp-up    | 50→400       | 4 min    |             |      |         |             |          |              |
| Spike      | 50→1000      | 3 min    |             |      |         |             |          |              |
| Stress     | to failure   | —        |             |      |         |             |          | What broke?  |
| Soak       | 200          | 1–2 h    |             |      |         |             |          | Memory trend |

---

## What usually breaks first (your stack)

- **Inventory / Order:** DB connections, locks, connection pool size (e.g. HikariCP).
- **API Gateway:** Thread pool or timeouts when backend is slow.
- **ECS:** Cold start and scaling delay (new tasks take 1–2 min); spike tests expose this.
- **RDS:** Max connections; more ECS tasks ⇒ more connections. Tune pool size per task and RDS max_connections.

So: **observe DB connections and latency first**; often the fix is DB or pool tuning, not more pods.

---

## Tools (this repo)

- **k6** scripts are in `load-testing/`:
  - Baseline, ramp-up, spike, stress (see `load-testing/README.md`).
- **Existing:** `InventoryControllerConcurrencyTest` (Java) — good for in-process concurrency and locking; use it for unit-level behaviour. Use k6 for system-level load.

---

## One-line summary

**You’re not only testing speed — you’re testing how the system reacts under pressure, what fails first, and whether it recovers.**

---

## Interview-ready line

*“We validate scalability with progressive load and ramp-up tests, spike tests for flash traffic, and stress tests to find limits, while watching ECS auto-scaling, latency, DB connections, and failure recovery.”*
