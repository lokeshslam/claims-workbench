import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { getJson } from '../../api/client'
import type { components } from '../../api/schema'
import { useCurrentAdjuster } from '../../shared/adjuster'
import type { ClaimStatus, ClaimType } from '../../shared/labels'

export type ClaimSummary = components['schemas']['ClaimSummaryResponse']
export type CaseloadPageData = components['schemas']['CaseloadPageResponse']
export type Workload = components['schemas']['WorkloadResponse']

/** Stages shown by default: Closed and Declined are hidden until chosen. */
export const ACTIVE_STATUSES: ClaimStatus[] = ['OPEN', 'UNDER_REVIEW', 'AWAITING_INFO', 'APPROVED', 'SETTLED']
const DEFAULT_SORT = 'age,desc'

/** Everything the caseload shows, read from and written to the URL (design.md section 3). `page` counts from 1. */
export interface CaseloadView {
  assignedTo: 'me' | 'all'
  statuses: ClaimStatus[]
  type: ClaimType | null
  q: string
  sort: string
  page: number
}

export function readView(params: URLSearchParams): CaseloadView {
  const status = params.get('status')
  return {
    assignedTo: params.get('assignedTo') === 'all' ? 'all' : 'me',
    statuses: status === null ? ACTIVE_STATUSES : (status.split(',').filter(Boolean) as ClaimStatus[]),
    type: (params.get('type') as ClaimType | null) ?? null,
    q: params.get('q') ?? '',
    sort: params.get('sort') ?? DEFAULT_SORT,
    page: Math.max(1, Number(params.get('page') ?? 1) || 1),
  }
}

/** Only values that differ from the defaults go into the URL, so the default view is plain /claims. */
/** Whether two stage lists hold the same stages, in any order. */
export function sameStages(a: ClaimStatus[], b: ClaimStatus[]): boolean {
  return a.length === b.length && a.every((stage) => b.includes(stage))
}

export function writeView(view: CaseloadView): URLSearchParams {
  const params = new URLSearchParams()
  if (view.assignedTo !== 'me') params.set('assignedTo', view.assignedTo)
  if (!sameStages(view.statuses, ACTIVE_STATUSES)) params.set('status', view.statuses.join(','))
  if (view.type) params.set('type', view.type)
  if (view.q) params.set('q', view.q)
  if (view.sort !== DEFAULT_SORT) params.set('sort', view.sort)
  if (view.page !== 1) params.set('page', String(view.page))
  return params
}

/** The API's query string. The API counts pages from 0; an empty stage list means every stage. */
function apiQuery(view: CaseloadView): string {
  const params = new URLSearchParams({
    assignedTo: view.assignedTo,
    sort: view.sort,
    page: String(view.page - 1),
    size: '20',
  })
  if (view.statuses.length > 0) params.set('status', view.statuses.join(','))
  if (view.type) params.set('type', view.type)
  if (view.q) params.set('q', view.q)
  return params.toString()
}

/** The adjuster is part of the key: "my claims" changes when someone else is chosen in the picker. */
export function useCaseload(view: CaseloadView) {
  const [adjusterId] = useCurrentAdjuster()
  return useQuery({
    queryKey: ['caseload', adjusterId, view],
    queryFn: ({ signal }) => getJson<CaseloadPageData>(`/api/v1/claims?${apiQuery(view)}`, signal),
    placeholderData: keepPreviousData,
    enabled: adjusterId !== null,
  })
}

export function useWorkload(assignedTo: 'me' | 'all') {
  const [adjusterId] = useCurrentAdjuster()
  return useQuery({
    queryKey: ['workload', adjusterId, assignedTo],
    queryFn: ({ signal }) => getJson<Workload>(`/api/v1/claims/workload?assignedTo=${assignedTo}`, signal),
    enabled: adjusterId !== null,
  })
}
