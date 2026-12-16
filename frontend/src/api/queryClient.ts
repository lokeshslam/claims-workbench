import { QueryClient } from '@tanstack/react-query'
import { ApiError } from './client'

/** Retry server errors and network failures twice. Never retry a 4xx: it will fail the same way again. */
export function shouldRetry(failureCount: number, error: unknown): boolean {
  if (error instanceof ApiError && error.status < 500) return false
  return failureCount < 2
}

/** The app's query client. Freshness is set per query (design.md section 3); this only sets the retry policy. */
export function createQueryClient(): QueryClient {
  return new QueryClient({ defaultOptions: { queries: { retry: shouldRetry } } })
}
