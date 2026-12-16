import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { beforeEach, describe, expect, it } from 'vitest'
import { setStoredAdjusterId } from '../../shared/adjuster'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { ClaimPage } from '../claim/ClaimPage'
import { demoAssessments, demoClaim, demoEstimates, demoHistory } from '../claim/testFixtures'
import type { ClaimSummary } from './api'
import { CaseloadPage } from './CaseloadPage'

const inr = (amount: string) => ({ amount, currency: 'INR' })

const demoRow: ClaimSummary = {
  id: 12,
  number: 'MC-2026-0012',
  claimantName: 'Rohan Iyer',
  type: 'MOTOR',
  status: 'UNDER_REVIEW',
  incidentDate: '2026-12-02',
  ageDays: 14,
  assignedAdjuster: { id: 1, name: 'Ananya Rao' },
  outstanding: inr('70000.00'),
  potential: inr('495000.00'),
  warningCount: 1,
}

const workload = {
  byStatus: [
    { status: 'OPEN', count: 4 },
    { status: 'UNDER_REVIEW', count: 6 },
    { status: 'AWAITING_INFO', count: 3 },
    { status: 'APPROVED', count: 2 },
    { status: 'DECLINED', count: 0 },
    { status: 'SETTLED', count: 0 },
    { status: 'CLOSED', count: 1 },
  ],
  totals: [
    { currency: 'INR', claims: 14, outstanding: inr('1240000.00'), potential: inr('5800000.00') },
    {
      currency: 'SGD',
      claims: 2,
      outstanding: { amount: '4200.00', currency: 'SGD' },
      potential: { amount: '18000.00', currency: 'SGD' },
    },
  ],
}

/** Serves the caseload and records the query string of every list request. */
function serve(items: ClaimSummary[] = [demoRow]) {
  const requests: URLSearchParams[] = []
  server.use(
    http.get('/api/v1/claims', ({ request }) => {
      requests.push(new URL(request.url).searchParams)
      return HttpResponse.json({ items, page: 0, size: 20, totalItems: items.length, totalPages: 1 })
    }),
    http.get('/api/v1/claims/workload', () => HttpResponse.json(workload)),
  )
  return requests
}

function renderCaseload(route = '/claims') {
  renderWithProviders(
    <Routes>
      <Route path="/claims" element={<CaseloadPage />} />
      <Route path="/claims/:claimId" element={<p>Claim page opened</p>} />
    </Routes>,
    { route },
  )
}

describe('CaseloadPage', () => {
  beforeEach(() => setStoredAdjusterId(1))

  it('lists my active claims, longest-waiting first, by default', async () => {
    const requests = serve()
    renderCaseload()

    const row = (await screen.findByText('MC-2026-0012')).closest('tr')!
    expect(within(row).getByText('Rohan Iyer')).toBeInTheDocument()
    expect(within(row).getByText('14 d')).toBeInTheDocument()
    expect(within(row).getByText('₹70,000')).toBeInTheDocument()
    expect(within(row).getByText('₹4,95,000')).toBeInTheDocument()
    expect(within(row).getByLabelText('1 warning')).toBeInTheDocument()
    expect(screen.queryByRole('columnheader', { name: 'Adjuster' })).not.toBeInTheDocument()
    expect(Object.fromEntries(requests[0])).toMatchObject({
      assignedTo: 'me',
      status: 'OPEN,UNDER_REVIEW,AWAITING_INFO,APPROVED,SETTLED',
      sort: 'age,desc',
      page: '0',
    })
  })

  it('reads filters, sort and page from the URL', async () => {
    const requests = serve()
    renderCaseload('/claims?assignedTo=all&status=CLOSED&type=PROPERTY&q=iyer&sort=outstanding,asc&page=2')

    expect(await screen.findByRole('columnheader', { name: 'Adjuster' })).toBeInTheDocument()
    expect(Object.fromEntries(requests[0])).toMatchObject({
      assignedTo: 'all',
      status: 'CLOSED',
      type: 'PROPERTY',
      q: 'iyer',
      sort: 'outstanding,asc',
      page: '1',
    })
  })

  it('sorts by a column when its header is clicked, then flips the direction', async () => {
    const user = userEvent.setup()
    const requests = serve()
    renderCaseload()
    await screen.findByText('MC-2026-0012')

    await user.click(screen.getByRole('button', { name: /Outstanding/ }))
    await waitFor(() => expect(requests.at(-1)?.get('sort')).toBe('outstanding,desc'))
    await user.click(screen.getByRole('button', { name: /Outstanding/ }))
    await waitFor(() => expect(requests.at(-1)?.get('sort')).toBe('outstanding,asc'))
  })

  it('shows a tile per stage and the exposure in each currency', async () => {
    serve()
    renderCaseload()

    const workload = await screen.findByRole('region', { name: 'Workload' })
    expect(within(workload).getByRole('button', { name: 'Under review, 6 claims' })).toBeInTheDocument()
    expect(within(workload).getByRole('button', { name: 'Closed, 1 claim' })).toBeInTheDocument()
    expect(within(workload).getByText('₹12,40,000')).toBeInTheDocument()
    expect(within(workload).getByText('₹58,00,000')).toBeInTheDocument()
    expect(within(workload).getByText(/^SGD\s4,200$/)).toBeInTheDocument()
    expect(within(workload).getByText(/^SGD\s18,000$/)).toBeInTheDocument()
  })

  it('filters to a stage from its tile, and back to every active stage on a second click', async () => {
    const user = userEvent.setup()
    const requests = serve()
    renderCaseload()
    const tile = await screen.findByRole('button', { name: 'Awaiting info, 3 claims' })

    await user.click(tile)
    await waitFor(() => expect(requests.at(-1)?.get('status')).toBe('AWAITING_INFO'))
    expect(tile).toHaveAttribute('aria-pressed', 'true')

    await user.click(tile)
    await waitFor(() => expect(requests.at(-1)?.get('status')).toBe('OPEN,UNDER_REVIEW,AWAITING_INFO,APPROVED,SETTLED'))
    expect(tile).toHaveAttribute('aria-pressed', 'false')
  })

  it('searches once typing stops, not on every keystroke', async () => {
    const user = userEvent.setup()
    const requests = serve()
    renderCaseload()
    await screen.findByText('MC-2026-0012')

    await user.type(screen.getByRole('textbox', { name: 'Search' }), 'iyer')

    await waitFor(() => expect(requests.at(-1)?.get('q')).toBe('iyer'))
    expect(requests.filter((request) => request.has('q')).map((request) => request.get('q'))).toEqual(['iyer'])
  })

  it('offers to clear the filters when nothing matches', async () => {
    const user = userEvent.setup()
    const requests = serve([])
    renderCaseload('/claims?q=nobody')

    await user.click(await screen.findByRole('button', { name: 'Clear filters' }))

    await waitFor(() => expect(requests.at(-1)?.has('q')).toBe(false))
  })

  it('opens a claim from its row', async () => {
    const user = userEvent.setup()
    serve()
    renderCaseload()

    await user.click(await screen.findByText('MC-2026-0012'))

    expect(await screen.findByText('Claim page opened')).toBeInTheDocument()
  })

  it("returns from a claim's back link to the same filtered list", async () => {
    const user = userEvent.setup()
    const requests = serve()
    server.use(
      http.get('/api/v1/claims/12', () => HttpResponse.json(demoClaim)),
      http.get('/api/v1/claims/12/estimates', () => HttpResponse.json(demoEstimates)),
      http.get('/api/v1/claims/12/history', () => HttpResponse.json(demoHistory)),
      http.get('/api/v1/claims/12/assessments', () => HttpResponse.json(demoAssessments)),
      http.get('/api/v1/claims/12/documents', () => HttpResponse.json([])),
      http.get('/api/v1/claims/12/messages', () => HttpResponse.json([])),
    )
    renderWithProviders(
      <Routes>
        <Route path="/claims" element={<CaseloadPage />} />
        <Route path="/claims/:claimId" element={<ClaimPage />} />
      </Routes>,
      { route: '/claims?q=iyer&sort=outstanding,asc' },
    )

    await user.click(await screen.findByText('MC-2026-0012'))
    await user.click(await screen.findByRole('link', { name: 'Back to the caseload' }))

    expect(await screen.findByRole('textbox', { name: 'Search' })).toHaveValue('iyer')
    expect(Object.fromEntries(requests.at(-1)!)).toMatchObject({ q: 'iyer', sort: 'outstanding,asc' })
  })
})
