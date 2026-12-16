import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import type { Assessment } from './api'
import { ClaimPage } from './ClaimPage'
import { demoClaim } from './testFixtures'

const inr = (amount: string) => ({ amount, currency: 'INR' })

function serve(assessments: () => Assessment[] = () => []) {
  server.use(
    http.get('/api/v1/claims/12', () => HttpResponse.json(demoClaim)),
    http.get('/api/v1/claims/12/estimates', () => HttpResponse.json([])),
    http.get('/api/v1/claims/12/history', () => HttpResponse.json([])),
    http.get('/api/v1/claims/12/assessments', () => HttpResponse.json(assessments())),
    http.get('/api/v1/claims/12/documents', () => HttpResponse.json([])),
    http.get('/api/v1/claims/12/messages', () => HttpResponse.json([])),
  )
}

async function openForm() {
  const user = userEvent.setup()
  renderWithProviders(
    <Routes>
      <Route path="/claims/:claimId" element={<ClaimPage />} />
    </Routes>,
    { route: '/claims/12' },
  )
  await user.click(await screen.findByRole('button', { name: 'Record assessment' }))
  return { user, dialog: await screen.findByRole('dialog') }
}

const estimateWarning = 'Latest estimate exceeds the reserve by ₹15,000'

describe('Recording an assessment', () => {
  it('records an accepted assessment with a new reserve', async () => {
    let sent: unknown = null
    let saved: Assessment[] = []
    serve(() => saved)
    server.use(
      http.post('/api/v1/claims/12/assessments', async ({ request }) => {
        sent = await request.json()
        saved = [
          {
            id: 1,
            liability: 'ACCEPT',
            liabilityPercent: 100,
            approvedAmount: inr('85000.00'),
            reserveAmount: inr('85000.00'),
            reserveReason: 'Revised estimate',
            acknowledgedWarnings: ['ESTIMATE_EXCEEDS_RESERVE'],
            notes: null,
            createdBy: { id: 1, name: 'Ananya Rao' },
            createdAt: '2026-12-16T10:00:00Z',
          },
        ]
        return HttpResponse.json({ ...demoClaim, version: 1 }, { status: 201 })
      }),
    )

    const { user, dialog } = await openForm()
    expect(within(dialog).getByLabelText(/Approved repair cost/)).toHaveValue('85000.00')
    const reserve = within(dialog).getByLabelText(/New reserve/)
    expect(reserve).toHaveValue('70000.00')
    await user.clear(reserve)
    await user.type(reserve, '85000.00')
    await user.type(within(dialog).getByLabelText(/Reason for the reserve change/), 'Revised estimate')
    await user.click(within(dialog).getByRole('checkbox', { name: estimateWarning }))
    await user.click(within(dialog).getByRole('button', { name: 'Record assessment' }))

    expect(await screen.findByText('Accept · 100% liability')).toBeInTheDocument()
    expect(sent).toEqual({
      liability: 'ACCEPT',
      liabilityPercent: null,
      approvedAmount: '85000.00',
      reserveAmount: '85000.00',
      reserveReason: 'Revised estimate',
      acknowledgedWarnings: ['ESTIMATE_EXCEEDS_RESERVE'],
      notes: null,
      version: 0,
    })
  })

  it('needs every warning acknowledged, but not information', async () => {
    serve()
    const { user, dialog } = await openForm()
    const submit = within(dialog).getByRole('button', { name: 'Record assessment' })

    expect(submit).toBeDisabled()
    expect(within(dialog).queryByRole('checkbox', { name: 'Excess applies: ₹5,000' })).not.toBeInTheDocument()
    await user.click(within(dialog).getByRole('checkbox', { name: estimateWarning }))
    expect(submit).toBeEnabled()
  })

  it('asks for the share when liability is partial', async () => {
    let sent: { liability?: string; liabilityPercent?: number } | null = null
    serve()
    server.use(
      http.post('/api/v1/claims/12/assessments', async ({ request }) => {
        sent = (await request.json()) as { liability: string; liabilityPercent: number }
        return HttpResponse.json({ ...demoClaim, version: 1 }, { status: 201 })
      }),
    )

    const { user, dialog } = await openForm()
    await user.click(within(dialog).getByRole('radio', { name: 'Partial' }))
    expect(within(dialog).getByLabelText(/Liability share/)).toHaveValue('50')
    await user.click(within(dialog).getByRole('checkbox', { name: estimateWarning }))
    await user.click(within(dialog).getByRole('button', { name: 'Record assessment' }))

    await waitFor(() => expect(sent).toMatchObject({ liability: 'PARTIAL', liabilityPercent: 50 }))
  })

  it('keeps the form when someone else changed the claim', async () => {
    serve()
    server.use(
      http.post('/api/v1/claims/12/assessments', () =>
        HttpResponse.json(
          {
            title: 'Conflict',
            status: 409,
            code: 'STALE_VERSION',
            detail: 'This claim was changed since you opened it',
            changedBy: 'Vikram Mehta',
            changedAt: '2026-12-16T08:32:00Z',
          },
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    )

    const { user, dialog } = await openForm()
    await user.type(within(dialog).getByLabelText(/Notes/), 'Checked photos')
    await user.click(within(dialog).getByRole('checkbox', { name: estimateWarning }))
    await user.click(within(dialog).getByRole('button', { name: 'Record assessment' }))

    expect(await within(dialog).findByText(/Changed by Vikram Mehta/)).toBeInTheDocument()
    expect(within(dialog).getByLabelText(/Notes/)).toHaveValue('Checked photos')
  })
})
