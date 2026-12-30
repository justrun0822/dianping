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
 * Result.fail returns HTTP 400 with errorCode "BUSINESS_ERROR" (or legacy HTTP 2xx with success=false).
 * Transport failures, auth/validation/not-found 4xx errors and 5xx responses remain system errors.
 */
export function classify(response) {
  const payload = parseResult(response)
  const businessRejected = payload?.success === false && (
    (response.status >= 200 && response.status < 300)
    || (response.status === 400 && payload?.errorCode === 'BUSINESS_ERROR')
  )
  const systemError = response.status === 0
    || (!businessRejected && response.status >= 400)
    || (!payload && response.status >= 200 && response.status < 300)

  systemErrors.add(systemError)
  if (businessRejected) businessRejections.add(1)
  return { payload, businessRejected, systemError }
}

export const summaryTrendStats = [
  'avg', 'min', 'p(50)', 'p(90)', 'p(95)', 'p(99)', 'max', 'count',
]
