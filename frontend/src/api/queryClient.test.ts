import { describe, expect, it } from 'vitest'
import { ApiError } from './client'
import { shouldRetry } from './queryClient'

describe('shouldRetry', () => {
  it('never retries a client error, which would fail the same way again', () => {
    expect(shouldRetry(0, new ApiError(404))).toBe(false)
    expect(shouldRetry(0, new ApiError(409))).toBe(false)
  })

  it('retries a server error twice', () => {
    expect(shouldRetry(0, new ApiError(503))).toBe(true)
    expect(shouldRetry(1, new ApiError(503))).toBe(true)
    expect(shouldRetry(2, new ApiError(503))).toBe(false)
  })

  it('retries a network failure', () => {
    expect(shouldRetry(0, new TypeError('Failed to fetch'))).toBe(true)
  })
})
