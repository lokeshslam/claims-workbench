import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { renderWithProviders } from '../test/render'
import { server } from '../test/server'
import { AdjusterPicker } from './AdjusterPicker'
import { setStoredAdjusterId } from './adjuster'

const adjusters = [
  { id: 1, name: 'Ananya Rao' },
  { id: 2, name: 'Vikram Mehta' },
]

// Mantine labels both the input (combobox) and its option list (listbox) "Working as", so query by role.
const picker = () => screen.getByRole('combobox', { name: 'Working as' })

describe('AdjusterPicker', () => {
  beforeEach(() => {
    server.use(http.get('/api/v1/adjusters', () => HttpResponse.json(adjusters)))
  })

  it('starts as the first adjuster when none has been chosen', async () => {
    renderWithProviders(<AdjusterPicker />)

    await waitFor(() => expect(picker()).toHaveValue('Ananya Rao'))
    expect(localStorage.getItem('workbench.adjusterId')).toBe('1')
  })

  it('shows the adjuster chosen earlier', async () => {
    setStoredAdjusterId(2)

    renderWithProviders(<AdjusterPicker />)

    await waitFor(() => expect(picker()).toHaveValue('Vikram Mehta'))
  })

  it('remembers a new choice', async () => {
    const user = userEvent.setup()
    renderWithProviders(<AdjusterPicker />)
    await waitFor(() => expect(picker()).toHaveValue('Ananya Rao'))

    await user.click(picker())
    await user.click(await screen.findByRole('option', { name: 'Vikram Mehta' }))

    expect(picker()).toHaveValue('Vikram Mehta')
    expect(localStorage.getItem('workbench.adjusterId')).toBe('2')
  })
})
