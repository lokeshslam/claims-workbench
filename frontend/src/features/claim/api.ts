import { queryOptions, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getBlob, getJson, sendDelete, sendForm, sendJson } from '../../api/client'
import type { components } from '../../api/schema'
import type { DocumentCategory } from '../../shared/labels'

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

export type Message = components['schemas']['MessageResponse']
export type Repairer = components['schemas']['RepairerResponse']

/** Re-check every 3 s while any message is still being sent, and stop once none are (design.md section 3). */
export function messagePollInterval(messages: Message[] | undefined): number | false {
  return messages?.some((message) => message.status === 'SENDING') ? 3000 : false
}

/** The thread with the claim's repairer, oldest first. Not fetched for a claim with no repairer. */
export function useMessages(claimId: number, enabled: boolean) {
  return useQuery({
    queryKey: ['claim', claimId, 'messages'],
    queryFn: ({ signal }) => getJson<Message[]>(`/api/v1/claims/${claimId}/messages`, signal),
    refetchInterval: (query) => messagePollInterval(query.state.data),
    enabled,
  })
}

/** The key identifies the draft, so sending the same draft twice can't create two messages (design.md section 6). */
export function useSendMessage(claimId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ body, idempotencyKey }: { body: string; idempotencyKey: string }) =>
      sendJson<Message>('POST', `/api/v1/claims/${claimId}/messages`, { body }, { 'Idempotency-Key': idempotencyKey }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['claim', claimId, 'messages'] }),
  })
}

export function useRetryMessage(claimId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (messageId: number) => sendJson<Message>('POST', `/api/v1/messages/${messageId}/retry`, {}),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['claim', claimId, 'messages'] }),
  })
}

export type InboundMessageRequest = components['schemas']['InboundMessageRequest']

/**
 * For the demo: plays the repairer's own system by calling the integration endpoint it would call (ADR 0007).
 * Afterwards the whole claim reloads, because a revised estimate changes the estimates and the warnings.
 */
export function useSimulateReply(claimId: number, repairerId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: InboundMessageRequest) =>
      sendJson<Message>('POST', `/api/v1/integrations/repairers/${repairerId}/messages`, request),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['claim', claimId] })
      void queryClient.invalidateQueries({ queryKey: ['caseload'] })
      void queryClient.invalidateQueries({ queryKey: ['workload'] })
    },
  })
}

export type ClaimDocument = components['schemas']['DocumentResponse']

export function useDocuments(claimId: number) {
  return useQuery({
    queryKey: ['claim', claimId, 'documents'],
    queryFn: ({ signal }) => getJson<ClaimDocument[]>(`/api/v1/claims/${claimId}/documents`, signal),
  })
}

export function useUploadDocument(claimId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ file, category }: { file: File; category: DocumentCategory }) => {
      const form = new FormData()
      form.append('file', file)
      form.append('category', category)
      return sendForm<ClaimDocument>(`/api/v1/claims/${claimId}/documents`, form)
    },
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['claim', claimId, 'documents'] }),
  })
}

export function useDeleteDocument(claimId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (documentId: number) => sendDelete(`/api/v1/documents/${documentId}`),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['claim', claimId, 'documents'] }),
  })
}

/** Downloads through fetch, so the adjuster header goes with it (a plain link can't send headers). */
export async function downloadDocument(doc: ClaimDocument): Promise<void> {
  const blob = await getBlob(`/api/v1/documents/${doc.id}/content`)
  const url = URL.createObjectURL(blob)
  const link = Object.assign(document.createElement('a'), { href: url, download: doc.fileName })
  link.click()
  URL.revokeObjectURL(url)
}
