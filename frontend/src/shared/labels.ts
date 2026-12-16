import type { components } from '../api/schema'

type Schemas = components['schemas']
export type ClaimStatus = Schemas['ClaimDetailResponse']['status']
export type ClaimType = Schemas['ClaimDetailResponse']['type']
export type Market = Schemas['ClaimDetailResponse']['market']
export type CoverType = Schemas['PolicyResponse']['coverType']
export type PolicyStatus = Schemas['PolicyResponse']['status']
export type LossType = Schemas['IncidentResponse']['lossType']

export const claimStatusLabel: Record<ClaimStatus, string> = {
  OPEN: 'Open',
  UNDER_REVIEW: 'Under review',
  AWAITING_INFO: 'Awaiting info',
  APPROVED: 'Approved',
  DECLINED: 'Declined',
  SETTLED: 'Settled',
  CLOSED: 'Closed',
}

export const claimTypeLabel: Record<ClaimType, string> = { MOTOR: 'Motor', PROPERTY: 'Property' }

export const marketLabel: Record<Market, string> = {
  IN_NORTH: 'India North',
  IN_SOUTH: 'India South',
  IN_EAST: 'India East',
  IN_WEST: 'India West',
  SG: 'Singapore',
  AE: 'UAE',
}

export const coverTypeLabel: Record<CoverType, string> = {
  COMPREHENSIVE: 'Comprehensive',
  THIRD_PARTY_ONLY: 'Third-party only',
  PROPERTY_STANDARD: 'Property standard',
}

export const policyStatusLabel: Record<PolicyStatus, string> = {
  ACTIVE: 'Active',
  CANCELLED: 'Cancelled',
  LAPSED: 'Lapsed',
}

export const lossTypeLabel: Record<LossType, string> = {
  OWN_DAMAGE: 'Own damage',
  THIRD_PARTY: 'Third-party liability',
  THEFT: 'Theft',
  FIRE: 'Fire',
  WATER_DAMAGE: 'Water damage',
}

const actionByTarget: Record<ClaimStatus, string> = {
  OPEN: 'Open',
  UNDER_REVIEW: 'Start review',
  AWAITING_INFO: 'Request info',
  APPROVED: 'Approve',
  DECLINED: 'Decline',
  SETTLED: 'Settle',
  CLOSED: 'Close',
}

/** Button text for moving a claim from one stage to another. */
export function stageActionLabel(from: ClaimStatus, to: ClaimStatus): string {
  if (to === 'UNDER_REVIEW' && from === 'AWAITING_INFO') return 'Resume review'
  if (to === 'UNDER_REVIEW' && from === 'CLOSED') return 'Reopen'
  return actionByTarget[to]
}

export type Liability = Schemas['AssessmentResponse']['liability']

export const liabilityLabel: Record<Liability, string> = { ACCEPT: 'Accept', PARTIAL: 'Partial', DECLINE: 'Decline' }

export type DocumentCategory = Schemas['DocumentResponse']['category']

export const documentCategoryLabel: Record<DocumentCategory, string> = {
  PHOTO: 'Photo',
  ESTIMATE: 'Repair estimate',
  POLICE_REPORT: 'Police report',
  OTHER: 'Other',
}
