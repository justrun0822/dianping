import { describe, expect, it, vi } from 'vitest'
import client from './request'
import { pollVoucherOrderStatus } from './voucher'

describe('pollVoucherOrderStatus', () => {
  it('polls until the 64-bit string orderId transitions from PENDING to SUCCEEDED', async () => {
    const orderId = '674123456789012345'
    const spy = vi.spyOn(client, 'request')
      .mockResolvedValueOnce({ data: { success: true, data: { orderId, status: 'PENDING' } } })
      .mockResolvedValueOnce({ data: { success: true, data: { orderId, status: 'SUCCEEDED' } } })

    const outcome = await pollVoucherOrderStatus(orderId, { maxAttempts: 5, intervalMs: 0 })

    expect(outcome).toEqual({ orderId, status: 'SUCCEEDED' })
    expect(spy).toHaveBeenCalledTimes(2)
    spy.mockRestore()
  })

  it('stops immediately when the order fails and is rolled back', async () => {
    const orderId = '674123456789012346'
    const spy = vi.spyOn(client, 'request')
      .mockResolvedValueOnce({ data: { success: true, data: { orderId, status: 'FAILED' } } })

    const outcome = await pollVoucherOrderStatus(orderId, { maxAttempts: 5, intervalMs: 0 })

    expect(outcome).toEqual({ orderId, status: 'FAILED' })
    expect(spy).toHaveBeenCalledTimes(1)
    spy.mockRestore()
  })
})
