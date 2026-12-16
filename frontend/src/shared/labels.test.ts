import { describe, expect, it } from 'vitest'
import { stageActionLabel } from './labels'

describe('stageActionLabel', () => {
  it('names a move back to review by where it comes from', () => {
    expect(stageActionLabel('OPEN', 'UNDER_REVIEW')).toBe('Start review')
    expect(stageActionLabel('AWAITING_INFO', 'UNDER_REVIEW')).toBe('Resume review')
    expect(stageActionLabel('CLOSED', 'UNDER_REVIEW')).toBe('Reopen')
  })

  it('names the decision moves as actions', () => {
    expect(stageActionLabel('UNDER_REVIEW', 'APPROVED')).toBe('Approve')
    expect(stageActionLabel('UNDER_REVIEW', 'DECLINED')).toBe('Decline')
    expect(stageActionLabel('UNDER_REVIEW', 'AWAITING_INFO')).toBe('Request info')
  })

  it('names the closing moves as actions', () => {
    expect(stageActionLabel('APPROVED', 'SETTLED')).toBe('Settle')
    expect(stageActionLabel('SETTLED', 'CLOSED')).toBe('Close')
  })
})
