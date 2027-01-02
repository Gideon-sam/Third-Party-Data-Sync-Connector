// Speed test of the history page: 20 users for 30 seconds.
// It only reads, so it never calls the partner and changes no data.
import http from 'k6/http'
import { check, sleep } from 'k6'

const API = __ENV.API_URL || 'http://host.docker.internal:8081/api'

export const options = {
  vus: 20,
  duration: '30s',
  thresholds: {
    http_req_duration: ['p(95)<500'], // 95 of 100 requests must be faster than 500 ms
    http_req_failed: ['rate<0.01'], // fewer than 1 of 100 may fail
  },
}

// Runs once: log in and give the token to all users
export function setup() {
  const body = JSON.stringify({ username: 'admin', password: __ENV.ADMIN_PASSWORD })
  const response = http.post(`${API}/auth/login`, body, { headers: { 'Content-Type': 'application/json' } })
  return response.json('token')
}

// Each user repeats this until the time is over
export default function (token) {
  const headers = { Authorization: `Bearer ${token}` }

  const all = http.get(`${API}/runs?page=0&size=20`, { headers })
  check(all, { 'history gives 200': (r) => r.status === 200 })

  const failed = http.get(`${API}/runs?status=FAILED&trigger=MANUAL`, { headers })
  check(failed, { 'filtered history gives 200': (r) => r.status === 200 })

  sleep(1) // a real user also reads the page
}
