import { describe, expect, it } from 'vitest'
import { mockEnabled } from './runtime'

describe('runtime configuration', () => {
  it('keeps mock data disabled unless explicitly enabled', () => {
    expect(mockEnabled).toBe(false)
  })
})
