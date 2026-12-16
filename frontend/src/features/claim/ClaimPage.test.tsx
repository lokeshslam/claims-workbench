import { screen, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { ClaimPage } from './ClaimPage'
import { demoAssessments, demoClaim, demoEstimates, demoHistory } from './testFixtures'

function serveClaim() {
  server.use(
    http.get('/api/v1/claims/12', () => HttpResponse.json(demoClaim)),
    http.get('/api/v1/claims/12/estimates', () => HttpResponse.json(demoEstimates)),
    http.get('/api/v1/claims/12/history', () => HttpResponse.json(demoHistory)),
    http.get('/api/v1/claims/12/assessments', () => HttpResponse.json(demoAssessments)),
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

describe('ClaimPage', () => {
  it('shows the claim with its money in Indian digit grouping', async () => {
    serveClaim()
    renderClaimPage()

    expect(await screen.findByRole('heading', { name: 'MC-2026-0012' })).toBeInTheDocument()
    expect(screen.getByText('Rear-ended by a bus at a red light.')).toBeInTheDocument()
    expect(screen.getByText('₹4,95,000')).toBeInTheDocument()
    expect(screen.getByText('₹5,00,000')).toBeInTheDocument()
  })

  it('links back to the caseload when opened directly', async () => {
    serveClaim()
    renderClaimPage()

    expect(await screen.findByRole('link', { name: 'Back to the caseload' })).toHaveAttribute('href', '/claims')
  })

  it('shows each warning with its amount', async () => {
    serveClaim()
    renderClaimPage()

    expect(await screen.findByText('Latest estimate exceeds the reserve by ₹15,000')).toBeInTheDocument()
    expect(screen.getByText('Excess applies: ₹5,000')).toBeInTheDocument()
  })

  it('disables a blocked stage and says why', async () => {
    serveClaim()
    renderClaimPage()

    expect(await screen.findByRole('button', { name: 'Approve' })).toBeDisabled()
    expect(screen.getByText('Approve: Record an assessment that accepts liability first')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Request info' })).toBeEnabled()
  })

  it('lists repair estimates newest first', async () => {
    serveClaim()
    renderClaimPage()

    const rows = within(await screen.findByRole('table')).getAllByRole('row')
    expect(rows[1]).toHaveTextContent('₹85,000')
    expect(rows[1]).toHaveTextContent('Latest')
    expect(rows[2]).toHaveTextContent('₹62,000')
  })

  it('keeps the claim usable when estimates fail to load', async () => {
    server.use(
      http.get('/api/v1/claims/12', () => HttpResponse.json(demoClaim)),
      http.get('/api/v1/claims/12/estimates', () => new HttpResponse(null, { status: 500 })),
      http.get('/api/v1/claims/12/history', () => HttpResponse.json(demoHistory)),
      http.get('/api/v1/claims/12/assessments', () => HttpResponse.json(demoAssessments)),
      http.get('/api/v1/claims/12/documents', () => HttpResponse.json([])),
      http.get('/api/v1/claims/12/messages', () => HttpResponse.json([])),
    )
    renderClaimPage()

    expect(await screen.findByText("Couldn't load repair estimates")).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'MC-2026-0012' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Retry' })).toBeInTheDocument()
  })

  it('shows the stage history newest first', async () => {
    serveClaim()
    renderClaimPage()

    expect(await screen.findByText('Open → Under review')).toBeInTheDocument()
    expect(screen.getByText('Claim registered')).toBeInTheDocument()
    expect(screen.getByText(/^System ·/)).toBeInTheDocument()
  })

  it('shows the current assessment', async () => {
    serveClaim()
    renderClaimPage()

    expect(await screen.findByText('Partial · 50% liability')).toBeInTheDocument()
    expect(screen.getByText('₹80,000')).toBeInTheDocument()
    expect(screen.getByText('Police report records both drivers as partly at fault.')).toBeInTheDocument()
  })

  it('says when a claim does not exist', async () => {
    server.use(
      http.get('/api/v1/claims/12', () =>
        HttpResponse.json(
          { title: 'Not Found', status: 404, detail: 'No claim with id 12', code: 'NOT_FOUND' },
          { status: 404, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    )
    renderClaimPage()

    expect(await screen.findByText('Claim not found')).toBeInTheDocument()
  })
})
