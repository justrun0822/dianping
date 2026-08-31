import http from 'k6/http'
import { check } from 'k6'
import exec from 'k6/execution'
import { SharedArray } from 'k6/data'
import { classify, summaryTrendStats } from './lib/metrics.js'

const baseUrl = __ENV.BASE_URL || 'http://localhost:18080'
const tokensFile = __ENV.REFRESH_TOKENS_FILE || '/data/refresh-tokens.json'
const tokens = new SharedArray('refresh tokens', () => JSON.parse(open(tokensFile)))
const requestedVus = Number(__ENV.VUS || Math.min(tokens.length, 20))

if (tokens.length < requestedVus) {
  throw new Error(`Need at least ${requestedVus} independent refresh sessions, got ${tokens.length}`)
}

export const options = {
  discardResponseBodies: false,
  summaryTrendStats,
  scenarios: {
    rotating_sessions: {
      executor: 'per-vu-iterations',
      vus: requestedVus,
      iterations: Number(__ENV.ITERATIONS || 20),
      maxDuration: __ENV.MAX_DURATION || '3m',
    },
  },
  thresholds: {
    system_error_rate: ['rate<0.001'],
    checks: ['rate>0.999'],
  },
}

export default function () {
  if (__ITER === 0) {
    http.cookieJar().set(baseUrl, 'hmdp_refresh', tokens[exec.vu.idInTest - 1], {
      path: '/api/user',
    })
  }
  const response = http.post(
    `${baseUrl}/api/user/refresh`,
    null,
    { tags: { scenario: 'auth-refresh' } },
  )
  const outcome = classify(response)
  check(response, {
    'refresh rotates and returns an access token': () => (
      !outcome.systemError
      && outcome.payload?.success === true
      && typeof outcome.payload?.data === 'string'
      && outcome.payload.data.split('.').length === 3
    ),
  })
}
