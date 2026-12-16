import { useQuery } from '@tanstack/react-query'
import { getJson } from '../../api/client'
import type { components } from '../../api/schema'

export type ClaimDetail = components['schemas']['ClaimDetailResponse']
export type Estimate = components['schemas']['EstimateResponse']
export type Warning = components['schemas']['WarningResponse']
export type StatusChange = components['schemas']['StatusChangeResponse']

/** The claim page's main data. Refetched when the tab regains focus (TanStack Query default, design.md section 3). */
export function useClaim(claimId: number, enabled: boolean) {
  return useQuery({
    queryKey: ['claim', claimId],
    queryFn: ({ signal }) => getJson<ClaimDetail>(`/api/v1/claims/${claimId}`, signal),
    enabled,
  })
}

/** Loaded separately so a failure here doesn't take the rest of the claim page down. */
export function useEstimates(claimId: number) {
  return useQuery({
    queryKey: ['claim', claimId, 'estimates'],
    queryFn: ({ signal }) => getJson<Estimate[]>(`/api/v1/claims/${claimId}/estimates`, signal),
  })
}

export function useHistory(claimId: number) {
  return useQuery({
    queryKey: ['claim', claimId, 'history'],
    queryFn: ({ signal }) => getJson<StatusChange[]>(`/api/v1/claims/${claimId}/history`, signal),
  })
}
