import { screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../test/render'
import { server } from '../test/server'
import { BackendDownBanner } from './BackendDownBanner'

describe('BackendDownBanner', () => {
  it('shows nothing while the backend is up', async () => {
    let checked = false
    server.use(
      http.get('/actuator/health', () => {
        checked = true
        return HttpResponse.json({ status: 'UP' })
      }),
    )

    renderWithProviders(<BackendDownBanner />)

    await waitFor(() => expect(checked).toBe(true))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('warns when the backend reports itself down', async () => {
    server.use(http.get('/actuator/health', () => HttpResponse.json({ status: 'DOWN' }, { status: 503 })))

    renderWithProviders(<BackendDownBanner />)

    expect(await screen.findByRole('alert')).toHaveTextContent("Can't reach the server")
  })

  it('warns when the backend cannot be reached', async () => {
    server.use(http.get('/actuator/health', () => HttpResponse.error()))

    renderWithProviders(<BackendDownBanner />)

    expect(await screen.findByRole('alert')).toHaveTextContent("Can't reach the server")
  })
})
