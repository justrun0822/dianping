import http from 'k6/http'
import { check } from 'k6'
import exec from 'k6/execution'
import { SharedArray } from 'k6/data'
import { Counter } from 'k6/metrics'
import { classify, summaryTrendStats } from './lib/metrics.js'

const baseUrl = __ENV.BASE_URL || 'http://localhost:18080'
const voucherId = __ENV.VOUCHER_ID || '900001'
const tokensFile = __ENV.ACCESS_TOKENS_FILE || '/data/access-tokens.json'
const tokens = new SharedArray('seckill access tokens', () => JSON.parse(open(tokensFile)))
const requestedVus = Number(__ENV.VUS || Math.min(tokens.length, 100))
const accepted = new Counter('seckill_accepted')

if (tokens.length < requestedVus) {
  throw new Error(`Need at least ${requestedVus} unique access tokens, got ${tokens.length}`)
}

export const options = {
  discardResponseBodies: false,
  summaryTrendStats,
  scenarios: {
    unique_buyers: {
      executor: 'per-vu-iterations',
      vus: requestedVus,
      iterations: 1,
      maxDuration: __ENV.MAX_DURATION || '2m',
    },
  },
  thresholds: {
    system_error_rate: ['rate<0.001'],
    checks: ['rate>0.999'],
  },
}

export default function () {
  const token = tokens[exec.vu.idInTest - 1]
  const response = http.post(
    `${baseUrl}/api/voucher-order/seckill/${voucherId}`,
    null,
    {
      headers: { Authorization: `Bearer ${token}` },
      tags: { scenario: 'seckill-acceptance' },
    },
  )
  const outcome = classify(response)
  if (outcome.payload?.success === true) accepted.add(1)
  check(response, {
    'request is accepted or explicitly rejected by business rules': () => (
      !outcome.systemError
      && (outcome.payload?.success === true || outcome.businessRejected)
    ),
  })
}
