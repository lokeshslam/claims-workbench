import { queryOptions, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getJson, sendJson } from '../../api/client'
import type { components } from '../../api/schema'

export type ClaimDetail = components['schemas']['ClaimDetailResponse']
export type Estimate = components['schemas']['EstimateResponse']
export type Warning = components['schemas']['WarningResponse']
export type StatusChange = components['schemas']['StatusChangeResponse']
export type TransitionRequest = components['schemas']['TransitionRequest']

/** The claim query, shared by the page and by anything that needs to reload the claim. */
export const claimQuery = (claimId: number) =>
  queryOptions({
    queryKey: ['claim', claimId],
    queryFn: ({ signal }) => getJson<ClaimDetail>(`/api/v1/claims/${claimId}`, signal),
  })

/** The claim page's main data. Refetched when the tab regains focus (TanStack Query default, design.md section 3). */
export function useClaim(claimId: number, enabled: boolean) {
  return useQuery({ ...claimQuery(claimId), enabled })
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

/** Moves a claim to another stage. The response is the updated claim, so the page updates without a refetch. */
export function useMoveClaim(claimId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: TransitionRequest) =>
      sendJson<ClaimDetail>('POST', `/api/v1/claims/${claimId}/transitions`, request),
    onSuccess: (claim) => {
      queryClient.setQueryData(claimQuery(claimId).queryKey, claim)
      void queryClient.invalidateQueries({ queryKey: ['claim', claimId, 'history'] })
      void queryClient.invalidateQueries({ queryKey: ['caseload'] })
      void queryClient.invalidateQueries({ queryKey: ['workload'] })
    },
  })
}

export type Assessment = components['schemas']['AssessmentResponse']

/** Newest first: the first one is the current assessment. */
export function useAssessments(claimId: number) {
  return useQuery({
    queryKey: ['claim', claimId, 'assessments'],
    queryFn: ({ signal }) => getJson<Assessment[]>(`/api/v1/claims/${claimId}/assessments`, signal),
  })
}

export type AssessmentRequest = components['schemas']['AssessmentRequest']

/** Records an assessment. The response is the updated claim (new reserve, version, warnings and stages). */
export function useRecordAssessment(claimId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: AssessmentRequest) =>
      sendJson<ClaimDetail>('POST', `/api/v1/claims/${claimId}/assessments`, request),
    onSuccess: (claim) => {
      queryClient.setQueryData(claimQuery(claimId).queryKey, claim)
      void queryClient.invalidateQueries({ queryKey: ['claim', claimId, 'assessments'] })
      void queryClient.invalidateQueries({ queryKey: ['caseload'] })
      void queryClient.invalidateQueries({ queryKey: ['workload'] })
    },
  })
}
