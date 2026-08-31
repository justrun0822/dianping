import http from 'k6/http'
import { check, sleep } from 'k6'
import { classify, summaryTrendStats } from './lib/metrics.js'

const baseUrl = __ENV.BASE_URL || 'http://localhost:18080'
const shopId = __ENV.SHOP_ID || '1'

export const options = {
  discardResponseBodies: false,
  summaryTrendStats,
  scenarios: {
    cold_start_burst: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 50),
      duration: __ENV.DURATION || '10s',
    },
  },
  thresholds: {
    system_error_rate: ['rate<0.001'],
    checks: ['rate>0.999'],
  },
}

export default function () {
  const response = http.get(`${baseUrl}/api/shop/${shopId}`, {
    tags: { scenario: 'shop-cache-cold' },
  })
  const outcome = classify(response)
  check(response, {
    'cold-start request eventually returns the shop': () => (
      !outcome.systemError
      && outcome.payload?.success === true
      && String(outcome.payload?.data?.id) === String(shopId)
    ),
  })
  sleep(Number(__ENV.SLEEP_SECONDS || 0.02))
}
