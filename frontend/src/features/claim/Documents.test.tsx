import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { setStoredAdjusterId } from '../../shared/adjuster'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { DocumentsPanel } from './DocumentsPanel'
import { demoDocuments } from './testFixtures'

const pdf = () => new File(['%PDF-1.7'], 'police-report.pdf', { type: 'application/pdf' })
const fileInput = () => document.querySelector('input[type="file"]') as HTMLInputElement

// Mantine labels both the Select's input (combobox) and its option list "Category", so query by role.
async function chooseCategory(user: ReturnType<typeof userEvent.setup>, label: string) {
  await user.click(screen.getByRole('combobox', { name: 'Category' }))
  await user.click(await screen.findByRole('option', { name: label }))
}

describe('DocumentsPanel', () => {
  beforeEach(() => setStoredAdjusterId(1))
  afterEach(() => vi.restoreAllMocks())

  it('lists documents with their category, size and who uploaded them', async () => {
    server.use(http.get('/api/v1/claims/12/documents', () => HttpResponse.json(demoDocuments)))
    renderWithProviders(<DocumentsPanel claimId={12} />)

    const row = (await screen.findByText('rear-damage.jpg')).closest('tr')!
    expect(within(row).getByText('Photo')).toBeInTheDocument()
    expect(within(row).getByText('2.4 MB')).toBeInTheDocument()
    expect(within(row).getByText(/^Ananya Rao/)).toBeInTheDocument()
  })

  it('uploads the chosen file with its category, with the button disabled until it finishes', async () => {
    const user = userEvent.setup()
    let release!: () => void
    const held = new Promise<void>((resolve) => (release = resolve))
    let listed = demoDocuments
    server.use(
      http.get('/api/v1/claims/12/documents', () => HttpResponse.json(listed)),
      http.post('/api/v1/claims/12/documents', async () => {
        await held
        listed = [{ ...demoDocuments[0], id: 8, fileName: 'police-report.pdf', category: 'POLICE_REPORT' }, ...demoDocuments]
        return HttpResponse.json(listed[0], { status: 201 })
      }),
    )
    // The test environment's fetch loses a File's name and bytes on the way to MSW (jsdom's File isn't Node's),
    // so check the form the app hands to fetch. Real browsers send it whole; the real-app check covers that.
    const fetchSpy = vi.spyOn(globalThis, 'fetch')
    renderWithProviders(<DocumentsPanel claimId={12} />)

    await user.upload(fileInput(), pdf())
    await chooseCategory(user, 'Police report')
    const button = screen.getByRole('button', { name: 'Upload' })
    await user.click(button)

    await waitFor(() => expect(button).toBeDisabled())
    const [, init] = fetchSpy.mock.calls.find(([, options]) => options?.method === 'POST')!
    const form = init!.body as FormData
    expect((form.get('file') as File).name).toBe('police-report.pdf')
    expect(form.get('category')).toBe('POLICE_REPORT')

    release()
    // A table cell, not just the text: the file picker also shows the chosen file's name.
    expect(await screen.findByRole('cell', { name: 'police-report.pdf' })).toBeInTheDocument()
  })

  it('says why an upload was refused', async () => {
    const user = userEvent.setup()
    server.use(
      http.get('/api/v1/claims/12/documents', () => HttpResponse.json([])),
      http.post('/api/v1/claims/12/documents', () =>
        HttpResponse.json(
          { status: 415, code: 'UNSUPPORTED_FILE_TYPE', detail: 'Only PDF, JPEG and PNG files can be uploaded' },
          { status: 415 },
        ),
      ),
    )
    renderWithProviders(<DocumentsPanel claimId={12} />)

    await user.upload(fileInput(), pdf())
    await chooseCategory(user, 'Other')
    await user.click(screen.getByRole('button', { name: 'Upload' }))

    expect(await screen.findByText('Only PDF, JPEG and PNG files can be uploaded')).toBeInTheDocument()
  })

  it('downloads a document with the adjuster header', async () => {
    const user = userEvent.setup()
    let headers: Headers | undefined
    server.use(
      http.get('/api/v1/claims/12/documents', () => HttpResponse.json(demoDocuments)),
      http.get('/api/v1/documents/7/content', ({ request }) => {
        headers = request.headers
        // A string body: a test-environment Blob is jsdom's, which Node's Response can't read (no stream()).
        return new HttpResponse('jpeg bytes', { headers: { 'Content-Type': 'image/jpeg' } })
      }),
    )
    URL.createObjectURL = vi.fn(() => 'blob:document')
    URL.revokeObjectURL = vi.fn()
    let savedAs: string | undefined
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      savedAs = this.download
    })
    renderWithProviders(<DocumentsPanel claimId={12} />)

    await user.click(await screen.findByRole('button', { name: 'Download rear-damage.jpg' }))

    await waitFor(() => expect(savedAs).toBe('rear-damage.jpg'))
    expect(headers?.get('X-Adjuster-Id')).toBe('1')
  })

  it('deletes a document after confirming', async () => {
    const user = userEvent.setup()
    let deleted = false
    server.use(
      http.get('/api/v1/claims/12/documents', () => HttpResponse.json(deleted ? [] : demoDocuments)),
      http.delete('/api/v1/documents/7', () => {
        deleted = true
        return new HttpResponse(null, { status: 204 })
      }),
    )
    renderWithProviders(<DocumentsPanel claimId={12} />)

    await user.click(await screen.findByRole('button', { name: 'Delete rear-damage.jpg' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Delete' }))

    expect(await screen.findByText('No documents yet')).toBeInTheDocument()
    expect(deleted).toBe(true)
  })
})
