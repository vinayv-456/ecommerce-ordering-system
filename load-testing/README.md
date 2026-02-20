# Load testing scripts (k6)

Run these against your ecommerce API (local or deployed) to observe behaviour under load.

## Install k6

- **Windows (scoop):** `scoop install k6`
- **macOS:** `brew install k6`
- **Linux:** [k6 install](https://grafana.com/docs/k6/latest/set-up/install-k6/)

## Set base URL and auth credentials

APIs require JWT. Scripts login automatically using `AUTH_EMAIL` and `AUTH_PASSWORD`.

**First time: register a load-test user** (replace with your ALB URL):

```bash
curl -X POST "http://ecommerce-alb-xxx.us-east-1.elb.amazonaws.com/api/auth/register" \
  -H "Content-Type: application/json" \
  -d '{"email":"loadtest@example.com","password":"LoadTest123!","name":"Load Tester"}'
```

Then set env vars and run:

```bash
# Bash/Git Bash
export BASE_URL="http://ecommerce-alb-1394914532.us-east-1.elb.amazonaws.com"
export AUTH_EMAIL="test1@gmail.com"
export AUTH_PASSWORD="password"

# Optional: override defaults
# export AUTH_EMAIL="your@email.com"
# export AUTH_PASSWORD="YourPassword"
```

On Windows PowerShell:

```powershell
$env:BASE_URL = "http://ecommerce-alb-xxx.us-east-1.elb.amazonaws.com"
$env:AUTH_EMAIL = "loadtest@example.com"
$env:AUTH_PASSWORD = "LoadTest123!"
```

## Scripts

| Script        | Purpose                         | When to run           |
| ------------- | ------------------------------- | --------------------- |
| `baseline.js` | Normal load, establish baseline | First run             |
| `ramp-up.js`  | Increase concurrency stepwise   | See scaling threshold |
| `spike.js`    | Sudden jump in users            | Flash-sale behaviour  |
| `stress.js`   | Push until errors               | Find breaking point   |

## Run

```bash
cd load-testing

# Baseline: 10 users, 5 min
k6 run baseline.js

# Ramp: 50 → 100 → 200 → 400 users
k6 run ramp-up.js

# Spike: 50 → 1000 in 10s, hold 2 min
k6 run spike.js

# Stress: ramp to 2000 users (tune as needed)
k6 run stress.js
```

Override base URL inline:

```bash
k6 run -e BASE_URL=http://localhost:8080 baseline.js
```

## Endpoints used

- **Read-only (no auth):** `GET /api/products` — safe for all scripts.
- If your gateway routes under a prefix (e.g. `/inventory/api/products`), set `BASE_URL` so that the path becomes `BASE_URL + /api/products`. Adjust inside the script if needed.

## What to watch

- **k6 output:** http_req_duration (avg, p95), http_req_failed (error %), iterations/s.
- **AWS/CloudWatch:** ALB request count, latency, 5xx; ECS CPU/memory and task count; RDS connections.

See **LOAD-TESTING-PLAN.md** in the repo root for the full test plan and metrics table.
