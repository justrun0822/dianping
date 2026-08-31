import { Counter, Rate } from 'k6/metrics'

export const systemErrors = new Rate('system_error_rate')
export const businessRejections = new Counter('business_rejections')

export function parseResult(response) {
  try {
    return response.json()
  } catch (_) {
    return null
  }
}

/**
 * Result.fail is a valid business rejection only when the server returned HTTP 2xx.
 * Transport failures, 4xx authentication/setup failures and 5xx responses are system errors.
 */
export function classify(response) {
  const payload = parseResult(response)
  const businessRejected = response.status >= 200
    && response.status < 300
    && payload?.success === false
  const systemError = response.status === 0
    || response.status >= 400
    || (!payload && response.status >= 200 && response.status < 300)

  systemErrors.add(systemError)
  if (businessRejected) businessRejections.add(1)
  return { payload, businessRejected, systemError }
}

export const summaryTrendStats = [
  'avg', 'min', 'p(50)', 'p(90)', 'p(95)', 'p(99)', 'max', 'count',
]
