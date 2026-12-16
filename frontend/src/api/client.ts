import { getStoredAdjusterId } from '../shared/adjuster'

/** RFC 9457 problem details, plus the `code` field every backend error carries. */
export interface ProblemDetail {
  type?: string
  title?: string
  status?: number
  detail?: string
  code?: string
  /** Extra fields some errors carry, for example changedBy and changedAt on STALE_VERSION. */
  [field: string]: unknown
}

export class ApiError extends Error {
  readonly status: number
  readonly code: string | undefined
  readonly problem: ProblemDetail | undefined

  constructor(status: number, problem?: ProblemDetail) {
    super(problem?.detail ?? problem?.title ?? `Request failed with status ${status}`)
    this.name = 'ApiError'
    this.status = status
    this.code = problem?.code
    this.problem = problem
  }
}

/** GET a JSON resource from the backend. Throws ApiError for any non-2xx response. */
export async function getJson<T>(path: string, signal?: AbortSignal): Promise<T> {
  const response = await fetch(new URL(path, window.location.origin), { headers: requestHeaders(), signal })
  if (!response.ok) throw new ApiError(response.status, await readProblem(response))
  return (await response.json()) as T
}

/** Send a JSON body and read the JSON response. Throws ApiError for any non-2xx response. */
export async function sendJson<T>(
  method: 'POST' | 'PUT',
  path: string,
  body: unknown,
  headers: Record<string, string> = {},
): Promise<T> {
  const response = await fetch(new URL(path, window.location.origin), {
    method,
    headers: { ...requestHeaders(), 'Content-Type': 'application/json', ...headers },
    body: JSON.stringify(body),
  })
  if (!response.ok) throw new ApiError(response.status, await readProblem(response))
  return (await response.json()) as T
}

function requestHeaders(): Record<string, string> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  const adjusterId = getStoredAdjusterId()
  if (adjusterId !== null) headers['X-Adjuster-Id'] = String(adjusterId)
  return headers
}

async function readProblem(response: Response): Promise<ProblemDetail | undefined> {
  if (!response.headers.get('content-type')?.includes('json')) return undefined
  try {
    return (await response.json()) as ProblemDetail
  } catch {
    return undefined
  }
}

/** POST a multipart form (file uploads). No Content-Type here: the browser sets it, with the part boundary. */
export async function sendForm<T>(path: string, form: FormData): Promise<T> {
  const response = await fetch(new URL(path, window.location.origin), { method: 'POST', headers: requestHeaders(), body: form })
  if (!response.ok) throw new ApiError(response.status, await readProblem(response))
  return (await response.json()) as T
}

/** GET a file. Accepts any type, since the server answers with the file's own content type. */
export async function getBlob(path: string): Promise<Blob> {
  const response = await fetch(new URL(path, window.location.origin), { headers: { ...requestHeaders(), Accept: '*/*' } })
  if (!response.ok) throw new ApiError(response.status, await readProblem(response))
  return response.blob()
}

/** DELETE a resource. The server answers 204 with no body. */
export async function sendDelete(path: string): Promise<void> {
  const response = await fetch(new URL(path, window.location.origin), { method: 'DELETE', headers: requestHeaders() })
  if (!response.ok) throw new ApiError(response.status, await readProblem(response))
}
