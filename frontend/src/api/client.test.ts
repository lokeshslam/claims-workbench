import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { setStoredAdjusterId } from '../shared/adjuster'
import { server } from '../test/server'
import { ApiError, getJson } from './client'

describe('getJson', () => {
  it('sends the chosen adjuster as X-Adjuster-Id', async () => {
    setStoredAdjusterId(2)
    let received: string | null = null
    server.use(
      http.get('/api/v1/probe', ({ request }) => {
        received = request.headers.get('X-Adjuster-Id')
        return HttpResponse.json({})
      }),
    )

    await getJson('/api/v1/probe')

    expect(received).toBe('2')
  })

  it('sends no X-Adjuster-Id before an adjuster is chosen', async () => {
    let received: string | null = 'not called'
    server.use(
      http.get('/api/v1/probe', ({ request }) => {
        received = request.headers.get('X-Adjuster-Id')
        return HttpResponse.json({})
      }),
    )

    await getJson('/api/v1/probe')

    expect(received).toBeNull()
  })

  it('throws an ApiError carrying the problem code', async () => {
    server.use(
      http.get('/api/v1/probe', () =>
        HttpResponse.json(
          { title: 'Unauthorized', status: 401, detail: 'No adjuster with id 99', code: 'UNKNOWN_ADJUSTER' },
          { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    )

    const error = await getJson('/api/v1/probe').catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ status: 401, code: 'UNKNOWN_ADJUSTER', message: 'No adjuster with id 99' })
  })
})
