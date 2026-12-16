import { screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../test/render'
import { server } from '../test/server'
import { BackendStatus } from './BackendStatus'

describe('BackendStatus', () => {
  it('shows the status the health endpoint reports', async () => {
    server.use(http.get('/actuator/health', () => HttpResponse.json({ status: 'UP' })))

    renderWithProviders(<BackendStatus />)

    expect(await screen.findByText('Backend UP')).toBeInTheDocument()
  })

  it('shows unavailable when the backend reports itself down', async () => {
    server.use(
      http.get('/actuator/health', () => HttpResponse.json({ status: 'DOWN' }, { status: 503 })),
    )

    renderWithProviders(<BackendStatus />)

    expect(await screen.findByText('Backend unavailable')).toBeInTheDocument()
  })

  it('shows unavailable when the backend cannot be reached', async () => {
    server.use(http.get('/actuator/health', () => HttpResponse.error()))

    renderWithProviders(<BackendStatus />)

    expect(await screen.findByText('Backend unavailable')).toBeInTheDocument()
  })
})
