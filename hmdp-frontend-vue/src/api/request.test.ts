import { describe, expect, it, vi } from 'vitest'
import { createSingleFlight, hasNewerAccessToken } from './request'

describe('createSingleFlight', () => {
  it('shares one refresh request between concurrent callers', async () => {
    let resolve!: (value: string) => void
    const pending = new Promise<string>((done) => { resolve = done })
    const factory = vi.fn(() => pending)
    const refresh = createSingleFlight(factory)

    const requests = [refresh(), refresh(), refresh()]
    expect(factory).toHaveBeenCalledTimes(1)
    resolve('new-access-token')

    await expect(Promise.all(requests)).resolves.toEqual([
      'new-access-token', 'new-access-token', 'new-access-token',
    ])
  })

  it('allows a later retry after a failed refresh', async () => {
    const factory = vi.fn()
      .mockRejectedValueOnce(new Error('expired'))
      .mockResolvedValueOnce('recovered')
    const refresh = createSingleFlight<string>(factory)

    await expect(refresh()).rejects.toThrow('expired')
    await expect(refresh()).resolves.toBe('recovered')
    expect(factory).toHaveBeenCalledTimes(2)
  })

  it('reuses a token refreshed by an earlier 401 before rotating again', () => {
    expect(hasNewerAccessToken('Bearer expired-token', 'new-token')).toBe(true)
    expect(hasNewerAccessToken('Bearer new-token', 'new-token')).toBe(false)
    expect(hasNewerAccessToken('Bearer expired-token', null)).toBe(false)
  })
})
