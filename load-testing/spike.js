/**
 * Spike test — sudden jump in traffic (flash-sale style).
 * Goal: See if scaling and gateway handle the spike; note 5xx and recovery.
 *
 * Run: k6 run spike.js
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
  return { token: loginRes.json().token };
}

export const options = {
  scenarios: {
    spike: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '10s', target: 50 },
        { duration: '10s', target: 1000 },
        { duration: '2m', target: 1000 },
        { duration: '30s', target: 0 },
      ],
      gracefulRampDown: '20s',
      startTime: '0s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.10'],
    http_req_duration: ['p(95)<10000'],
  },
};

export default function (data) {
  const res = http.get(`${BASE_URL}/api/products`, {
    headers: { Authorization: `Bearer ${data.token}` },
  });
  check(res, { 'status 200': (r) => r.status === 200 });
  sleep(0.2);
}
