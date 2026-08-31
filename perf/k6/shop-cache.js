import http from 'k6/http'
import { check, sleep } from 'k6'
import { classify, summaryTrendStats } from './lib/metrics.js'

const baseUrl = __ENV.BASE_URL || 'http://localhost:18080'
const shopId = __ENV.SHOP_ID || '1'

export const options = {
  discardResponseBodies: false,
  summaryTrendStats,
  scenarios: {
    shop_detail: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 20),
      duration: __ENV.DURATION || '30s',
    },
  },
  thresholds: {
    system_error_rate: ['rate<0.001'],
    checks: ['rate>0.999'],
  },
}

export function setup() {
  // One explicit warm-up request is excluded from the measured default function.
  const response = http.get(`${baseUrl}/api/shop/${shopId}`, { tags: { phase: 'warmup' } })
  check(response, { 'warm-up shop exists': (res) => res.status === 200 && res.json()?.success === true })
}

export default function () {
  const response = http.get(`${baseUrl}/api/shop/${shopId}`, { tags: { scenario: 'shop-cache' } })
  const outcome = classify(response)
  check(response, {
    'shop response is successful': () => !outcome.systemError && outcome.payload?.success === true,
    'shop payload has expected id': () => String(outcome.payload?.data?.id) === String(shopId),
  })
  sleep(Number(__ENV.SLEEP_SECONDS || 0.05))
}
