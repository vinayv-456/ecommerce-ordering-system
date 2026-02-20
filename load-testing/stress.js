/**
 * Stress test — push until errors or unacceptable latency.
 * Goal: Find breaking point and what fails first (app, DB, gateway).
 *
 * Run: k6 run stress.js
 * Tune: Increase max VUs in stages if your system can handle more.
 */
import http from "k6/http";
import { check, sleep } from "k6";

const BASE_URL =
  __ENV.BASE_URL ||
  "http://ecommerce-alb-1394914532.us-east-1.elb.amazonaws.com";
const AUTH_EMAIL = __ENV.AUTH_EMAIL || "test1@gmail.com";
const AUTH_PASSWORD = __ENV.AUTH_PASSWORD || "password";

export function setup() {
  const loginRes = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({
      email: AUTH_EMAIL,
      password: AUTH_PASSWORD,
    }),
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
    stress: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "2m", target: 500 },
        { duration: "2m", target: 1000 },
        { duration: "2m", target: 1500 },
        { duration: "2m", target: 2000 },
        { duration: "2m", target: 0 },
      ],
      gracefulRampDown: "30s",
      startTime: "0s",
    },
  },
  thresholds: {
    http_req_failed: ["rate<0.20"],
    http_req_duration: ["p(95)<15000"],
  },
};

export default function (data) {
  const res = http.get(`${BASE_URL}/api/products`, {
    headers: { Authorization: `Bearer ${data.token}` },
  });
  check(res, { "status 200": (r) => r.status === 200 });
  sleep(0.2);
}
