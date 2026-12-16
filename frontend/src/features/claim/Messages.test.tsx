import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { beforeEach, describe, expect, it } from 'vitest'
import { setStoredAdjusterId } from '../../shared/adjuster'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { messagePollInterval, type Message } from './api'
import { ClaimPage } from './ClaimPage'
import { MessagesPanel } from './MessagesPanel'
import { demoClaim, demoEstimates, demoMessages } from './testFixtures'

const sharma = { id: 1, name: 'Sharma Auto Works', city: 'New Delhi' }

const sendingMessage: Message = {
  id: 3,
  direction: 'OUTBOUND',
  body: 'Is the car ready?',
  status: 'SENDING',
  attempts: 0,
  lastError: null,
  sentBy: { id: 1, name: 'Ananya Rao' },
  repairer: sharma,
  createdAt: '2026-12-16T05:00:00Z',
  deliveredAt: null,
}

const failedMessage: Message = { ...sendingMessage, id: 4, status: 'FAILED', attempts: 5, lastError: 'Repairer system unavailable' }

const messageBox = () => screen.findByRole('textbox', { name: 'Message to Sharma Auto Works' })

describe('MessagesPanel', () => {
  beforeEach(() => setStoredAdjusterId(1))

  it('shows who sent each message and whether it arrived', async () => {
    server.use(http.get('/api/v1/claims/12/messages', () => HttpResponse.json(demoMessages)))
    renderWithProviders(<MessagesPanel claim={demoClaim} />)

    expect(await screen.findByText('Please share photos of the rear panel before starting any repairs.')).toBeInTheDocument()
    expect(screen.getByText(/^Ananya Rao to Sharma Auto Works/)).toBeInTheDocument()
    expect(screen.getByText(/^From Sharma Auto Works/)).toBeInTheDocument()
    expect(screen.getByText('Delivered')).toBeInTheDocument()
    expect(screen.getByText('Received')).toBeInTheDocument()
  })

  it('sends the draft with an idempotency key, then clears it', async () => {
    const user = userEvent.setup()
    let thread: Message[] = []
    const posts: { key: string | null; body: unknown }[] = []
    server.use(
      http.get('/api/v1/claims/12/messages', () => HttpResponse.json(thread)),
      http.post('/api/v1/claims/12/messages', async ({ request }) => {
        posts.push({ key: request.headers.get('Idempotency-Key'), body: await request.json() })
        thread = [sendingMessage]
        return HttpResponse.json(sendingMessage, { status: 202 })
      }),
    )
    renderWithProviders(<MessagesPanel claim={demoClaim} />)

    await user.type(await messageBox(), 'Is the car ready?')
    await user.click(screen.getByRole('button', { name: 'Send' }))

    expect(await screen.findByText('Sending')).toBeInTheDocument()
    expect(posts).toEqual([{ key: expect.stringMatching(/^[0-9a-f-]{36}$/), body: { body: 'Is the car ready?' } }])
    expect(await messageBox()).toHaveValue('')
  })

  it('sends again with the same key after a failed attempt', async () => {
    const user = userEvent.setup()
    const keys: (string | null)[] = []
    server.use(
      http.get('/api/v1/claims/12/messages', () => HttpResponse.json([])),
      http.post('/api/v1/claims/12/messages', ({ request }) => {
        keys.push(request.headers.get('Idempotency-Key'))
        return keys.length === 1 ? HttpResponse.error() : HttpResponse.json(sendingMessage, { status: 202 })
      }),
    )
    renderWithProviders(<MessagesPanel claim={demoClaim} />)

    await user.type(await messageBox(), 'Is the car ready?')
    await user.click(screen.getByRole('button', { name: 'Send' }))
    expect(await screen.findByText(/send it again/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Send' }))

    await waitFor(() => expect(keys).toHaveLength(2))
    expect(keys[1]).toBe(keys[0])
  })

  it('retries a message that could not be delivered', async () => {
    const user = userEvent.setup()
    let retried = false
    server.use(
      http.get('/api/v1/claims/12/messages', () => HttpResponse.json([failedMessage])),
      http.post('/api/v1/messages/4/retry', () => {
        retried = true
        return HttpResponse.json({ ...failedMessage, status: 'SENDING', attempts: 0, lastError: null }, { status: 202 })
      }),
    )
    renderWithProviders(<MessagesPanel claim={demoClaim} />)

    expect(await screen.findByText('Not delivered after 5 attempts: Repairer system unavailable')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Retry' }))

    await waitFor(() => expect(retried).toBe(true))
  })

  it('says so when the claim has no repairer', () => {
    renderWithProviders(<MessagesPanel claim={{ ...demoClaim, repairer: null }} />)

    expect(screen.getByText('No repairer is assigned to this claim, so there is no one to message.')).toBeInTheDocument()
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
  })

  it('re-checks every 3 s only while a message is sending', () => {
    expect(messagePollInterval([...demoMessages, sendingMessage])).toBe(3000)
    expect(messagePollInterval(demoMessages)).toBe(false)
    expect(messagePollInterval(undefined)).toBe(false)
  })
})

const replyMessage: Message = {
  ...sendingMessage,
  id: 5,
  direction: 'INBOUND',
  body: 'Rear panel also needs replacing.',
  status: 'RECEIVED',
  sentBy: null,
}

describe('Simulate repairer reply', () => {
  beforeEach(() => setStoredAdjusterId(1))

  it('sends a reply with a revised estimate, and the new estimate appears', async () => {
    const user = userEvent.setup()
    let estimates = demoEstimates
    let reply: unknown
    server.use(
      http.get('/api/v1/claims/12', () => HttpResponse.json(demoClaim)),
      http.get('/api/v1/claims/12/estimates', () => HttpResponse.json(estimates)),
      http.get('/api/v1/claims/12/history', () => HttpResponse.json([])),
      http.get('/api/v1/claims/12/assessments', () => HttpResponse.json([])),
      http.get('/api/v1/claims/12/documents', () => HttpResponse.json([])),
      http.get('/api/v1/claims/12/messages', () => HttpResponse.json([])),
      http.post('/api/v1/integrations/repairers/1/messages', async ({ request }) => {
        reply = await request.json()
        estimates = [{ ...demoEstimates[0], id: 99, amount: { amount: '95000.00', currency: 'INR' } }, ...demoEstimates]
        return HttpResponse.json(replyMessage, { status: 201 })
      }),
    )
    renderWithProviders(
      <Routes>
        <Route path="/claims/:claimId" element={<ClaimPage />} />
      </Routes>,
      { route: '/claims/12' },
    )

    await user.click(await screen.findByRole('button', { name: 'Simulate repairer reply' }))
    await user.type(screen.getByRole('textbox', { name: 'Reply' }), 'Rear panel also needs replacing.')
    await user.type(screen.getByRole('textbox', { name: 'Revised estimate in INR (optional)' }), '95000')
    await user.click(screen.getByRole('button', { name: 'Send reply' }))

    expect(await screen.findByText('₹95,000')).toBeInTheDocument()
    expect(reply).toEqual({
      claimNumber: 'MC-2026-0012',
      body: 'Rear panel also needs replacing.',
      revisedEstimate: { amount: '95000', currency: 'INR' },
    })
  })

  it('sends a reply without an estimate and closes', async () => {
    const user = userEvent.setup()
    let reply: unknown
    server.use(
      http.get('/api/v1/claims/12/messages', () => HttpResponse.json([])),
      http.post('/api/v1/integrations/repairers/1/messages', async ({ request }) => {
        reply = await request.json()
        return HttpResponse.json(replyMessage, { status: 201 })
      }),
    )
    renderWithProviders(<MessagesPanel claim={demoClaim} />)

    await user.click(await screen.findByRole('button', { name: 'Simulate repairer reply' }))
    await user.type(screen.getByRole('textbox', { name: 'Reply' }), 'Car is ready for collection.')
    await user.click(screen.getByRole('button', { name: 'Send reply' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(reply).toEqual({ claimNumber: 'MC-2026-0012', body: 'Car is ready for collection.', revisedEstimate: null })
  })
})
