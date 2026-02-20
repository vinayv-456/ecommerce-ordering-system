/**
 * Pool exhaustion lab — hammer the API to saturate HikariCP.
 * Use with a small pool (e.g. maximum-pool-size=3) to observe:
 *   - hikaricp.connections.active = max
 *   - hikaricp.connections.pending > 0
 *   - Connection timeout errors in logs
 *
 * Prerequisites:
 *   - Set spring.datasource.hikari.maximum-pool-size=3 in inventory-service-local.properties
 *   - Start system, then: k6 run pool-exhaustion.js
 *
 * Watch pool: watch -n 1 'curl -s http://localhost:8083/actuator/pool-status'
 */
import http from "k6/http";
import { check, sleep } from "k6";

const BASE_URL =
  __ENV.BASE_URL || "http://localhost:8080";
const AUTH_EMAIL = __ENV.AUTH_EMAIL || "loadtest@example.com";
const AUTH_PASSWORD = __ENV.AUTH_PASSWORD || "LoadTest123!";

export function setup() {
  const loginRes = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({ email: AUTH_EMAIL, password: AUTH_PASSWORD }),
    { headers: { "Content-Type": "application/json" } },
  );
  if (loginRes.status !== 200) {
    throw new Error(
      `Login failed (${loginRes.status}). Register a user first: POST /api/auth/register`,
    );
  }
  return { token: loginRes.json().token };
}

export const options = {
  scenarios: {
    exhaust: {
      executor: "constant-vus",
      vus: 50,
      duration: "1m",
      startTime: "0s",
    },
  },
  thresholds: {
    http_req_failed: ["rate<0.50"],
    http_req_duration: ["p(95)<15000"],
  },
};

export default function (data) {
  const res = http.get(`${BASE_URL}/api/products`, {
    headers: { Authorization: `Bearer ${data.token}` },
  });
  check(res, { "status 200": (r) => r.status === 200 });
  sleep(0.1);
}
