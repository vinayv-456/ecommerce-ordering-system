/**
 * Baseline load test — normal traffic, no stress.
 * Goal: Establish normal latency and zero errors.
 *
 * Run: k6 run baseline.js
 * Or:  k6 run -e BASE_URL=http://... -e AUTH_EMAIL=... -e AUTH_PASSWORD=... baseline.js
 */
import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const AUTH_EMAIL = __ENV.AUTH_EMAIL || 'loadtest@example.com';
const AUTH_PASSWORD = __ENV.AUTH_PASSWORD || 'LoadTest123!';

export function setup() {
  const loginRes = http.post(`${BASE_URL}/api/auth/login`, JSON.stringify({
    email: AUTH_EMAIL,
    password: AUTH_PASSWORD,
  }), { headers: { 'Content-Type': 'application/json' } });
  if (loginRes.status !== 200) {
    throw new Error(`Login failed (${loginRes.status}). Register a user first: POST /api/auth/register`);
  }
  const body = loginRes.json();
  return { token: body.token };
}

export const options = {
  scenarios: {
    baseline: {
      executor: 'constant-vus',
      vus: 10,
      duration: '5m',
      startTime: '0s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<2000'],
  },
};

export default function (data) {
  const res = http.get(`${BASE_URL}/api/products`, {
    headers: { Authorization: `Bearer ${data.token}` },
  });
  check(res, { 'status 200': (r) => r.status === 200 });
  sleep(0.5);
}
