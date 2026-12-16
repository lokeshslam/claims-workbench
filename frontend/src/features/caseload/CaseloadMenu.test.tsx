import { screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../../test/render'
import { CaseloadMenu } from './CaseloadMenu'

const link = (name: string) => screen.getByRole('link', { name })

describe('CaseloadMenu', () => {
  it('links each saved view of the caseload', () => {
    renderWithProviders(<CaseloadMenu />, { route: '/claims' })

    expect(link('My caseload')).toHaveAttribute('href', '/claims')
    expect(link('All claims')).toHaveAttribute('href', '/claims?assignedTo=all')
    expect(link('Awaiting info')).toHaveAttribute('href', '/claims?status=AWAITING_INFO')
    expect(link('Ready to settle')).toHaveAttribute('href', '/claims?status=APPROVED')
  })

  it('marks the view the caseload shows, whatever its search, sort or page', () => {
    renderWithProviders(<CaseloadMenu />, { route: '/claims?status=APPROVED&q=iyer&sort=outstanding,asc&page=2' })

    expect(link('Ready to settle')).toHaveAttribute('aria-current', 'page')
    expect(link('My caseload')).not.toHaveAttribute('aria-current')
  })

  it('marks no view on a claim page', () => {
    renderWithProviders(<CaseloadMenu />, { route: '/claims/12' })

    for (const name of ['My caseload', 'All claims', 'Awaiting info', 'Ready to settle']) {
      expect(link(name)).not.toHaveAttribute('aria-current')
    }
  })
})
