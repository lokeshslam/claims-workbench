import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import type { ClaimDetail } from './api'
import { ClaimPage } from './ClaimPage'
import { demoClaim } from './testFixtures'

const inr = (amount: string) => ({ amount, currency: 'INR' })

function serve(claim: ClaimDetail = demoClaim) {
  server.use(
    http.get('/api/v1/claims/12', () => HttpResponse.json(claim)),
    http.get('/api/v1/claims/12/estimates', () => HttpResponse.json([])),
    http.get('/api/v1/claims/12/history', () => HttpResponse.json([])),
    http.get('/api/v1/claims/12/assessments', () => HttpResponse.json([])),
    http.get('/api/v1/claims/12/documents', () => HttpResponse.json([])),
    http.get('/api/v1/claims/12/messages', () => HttpResponse.json([])),
  )
}

function renderClaimPage() {
  renderWithProviders(
    <Routes>
      <Route path="/claims/:claimId" element={<ClaimPage />} />
    </Routes>,
    { route: '/claims/12' },
  )
}

async function openDialog(action: string) {
  const user = userEvent.setup()
  await user.click(await screen.findByRole('button', { name: action }))
  return { user, dialog: await screen.findByRole('dialog') }
}

describe('Changing a claim stage', () => {
  it('declines with a reason and shows the new stage', async () => {
    serve()
    let sent: unknown = null
    server.use(
      http.post('/api/v1/claims/12/transitions', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({
          ...demoClaim,
          status: 'DECLINED',
          version: 1,
          nextStages: [{ to: 'CLOSED', allowed: true, blockedReason: null }],
        })
      }),
    )
    renderClaimPage()

    const { user, dialog } = await openDialog('Decline')
    expect(within(dialog).getByRole('button', { name: 'Decline' })).toBeDisabled()
    await user.type(within(dialog).getByLabelText(/Reason/), 'Own damage is not covered')
    await user.click(within(dialog).getByRole('button', { name: 'Decline' }))

    expect(await screen.findByText('Declined')).toBeInTheDocument()
    expect(sent).toEqual({ to: 'DECLINED', reason: 'Own damage is not covered', payment: null, version: 0 })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('keeps what was typed when someone else changed the claim', async () => {
    serve()
    let claimRequests = 0
    server.use(
      http.get('/api/v1/claims/12', () => {
        claimRequests += 1
        return HttpResponse.json(claimRequests === 1 ? demoClaim : { ...demoClaim, version: 1 })
      }),
      http.post('/api/v1/claims/12/transitions', () =>
        HttpResponse.json(
          {
            title: 'Conflict',
            status: 409,
            detail: 'This claim was changed since you opened it',
            code: 'STALE_VERSION',
            currentVersion: 1,
            changedBy: 'Vikram Mehta',
            changedAt: '2026-12-16T08:32:00Z',
          },
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    )
    renderClaimPage()

    const { user, dialog } = await openDialog('Decline')
    await user.type(within(dialog).getByLabelText(/Reason/), 'Own damage is not covered')
    await user.click(within(dialog).getByRole('button', { name: 'Decline' }))

    expect(await within(dialog).findByText(/Changed by Vikram Mehta/)).toBeInTheDocument()
    expect(within(dialog).getByLabelText(/Reason/)).toHaveValue('Own damage is not covered')

    await user.click(within(dialog).getByRole('button', { name: 'Reload claim' }))

    await waitFor(() => expect(claimRequests).toBe(2))
    await waitFor(() => expect(within(dialog).queryByText(/Changed by/)).not.toBeInTheDocument())
    expect(within(dialog).getByLabelText(/Reason/)).toHaveValue('Own damage is not covered')
  })

  it('pre-fills the payment when settling', async () => {
    const approved: ClaimDetail = {
      ...demoClaim,
      status: 'APPROVED',
      warnings: [],
      money: { ...demoClaim.money, payable: inr('65000.00') },
      nextStages: [{ to: 'SETTLED', allowed: true, blockedReason: null }],
    }
    serve(approved)
    let sent: unknown = null
    server.use(
      http.post('/api/v1/claims/12/transitions', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({ ...approved, status: 'SETTLED', version: 1, nextStages: [] })
      }),
    )
    renderClaimPage()

    const { user, dialog } = await openDialog('Settle')
    expect(within(dialog).getByLabelText(/Payment amount/)).toHaveValue('65000.00')
    expect(within(dialog).getByLabelText(/Payee/)).toHaveValue('Sharma Auto Works')
    await user.click(within(dialog).getByRole('button', { name: 'Settle' }))

    await waitFor(() =>
      expect(sent).toEqual({
        to: 'SETTLED',
        reason: null,
        payment: { amount: '65000.00', payee: 'Sharma Auto Works' },
        version: 0,
      }),
    )
  })

  it('shows why the server refused the change', async () => {
    serve()
    server.use(
      http.post('/api/v1/claims/12/transitions', () =>
        HttpResponse.json(
          {
            title: 'Unprocessable',
            status: 422,
            code: 'TRANSITION_NOT_ALLOWED',
            detail: "A claim that is settled can't move to awaiting info",
          },
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    )
    renderClaimPage()

    const { user, dialog } = await openDialog('Request info')
    await user.click(within(dialog).getByRole('button', { name: 'Request info' }))

    expect(await within(dialog).findByText("A claim that is settled can't move to awaiting info")).toBeInTheDocument()
  })
})
