import { Alert, Button, Checkbox, Group, Modal, NumberInput, SegmentedControl, Stack, TextInput, Textarea } from '@mantine/core'
import { useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '../../api/client'
import { formatMoney } from '../../shared/format'
import { liabilityLabel, type Liability } from '../../shared/labels'
import { claimQuery, useRecordAssessment, type ClaimDetail } from './api'
import { ConflictAlert } from './ConflictAlert'

/**
 * Records the adjuster's decision (design.md section 2.5). The claim version is captured when the dialog opens.
 * Every warning (not information) must be ticked; a changed reserve needs a reason.
 */
export function AssessmentDialog({ claim, onClose }: { claim: ClaimDetail; onClose: () => void }) {
  const queryClient = useQueryClient()
  const record = useRecordAssessment(claim.id)
  const [version, setVersion] = useState(claim.version)
  const [liability, setLiability] = useState<Liability>('ACCEPT')
  const [percent, setPercent] = useState<string | number>(50)
  const [approved, setApproved] = useState(claim.money.latestEstimate?.amount ?? '0.00')
  const [reserve, setReserve] = useState(claim.money.reserve.amount)
  const [reserveReason, setReserveReason] = useState('')
  const [acknowledged, setAcknowledged] = useState<string[]>([])
  const [notes, setNotes] = useState('')

  const toAcknowledge = claim.warnings.filter((warning) => warning.severity === 'WARNING')
  const reserveChanged = Number(reserve) !== Number(claim.money.reserve.amount)
  const share = Number(percent)
  const conflict = record.error instanceof ApiError && record.error.code === 'STALE_VERSION' ? record.error : null
  const otherError = record.error && !conflict ? record.error : null
  const canSubmit =
    !record.isPending &&
    !conflict &&
    (liability !== 'PARTIAL' || (Number.isInteger(share) && share >= 1 && share <= 99)) &&
    (liability === 'DECLINE' || approved.trim() !== '') &&
    reserve.trim() !== '' &&
    (!reserveChanged || reserveReason.trim() !== '') &&
    toAcknowledge.every((warning) => acknowledged.includes(warning.code))

  async function reload() {
    const fresh = await queryClient.fetchQuery({ ...claimQuery(claim.id), staleTime: 0 })
    setVersion(fresh.version)
    record.reset()
  }

  function submit() {
    record.mutate(
      {
        liability,
        liabilityPercent: liability === 'PARTIAL' ? share : null,
        approvedAmount: liability === 'DECLINE' ? '0.00' : approved.trim(),
        reserveAmount: reserve.trim(),
        reserveReason: reserveReason.trim() === '' ? null : reserveReason.trim(),
        acknowledgedWarnings: acknowledged,
        notes: notes.trim() === '' ? null : notes.trim(),
        version,
      },
      { onSuccess: onClose },
    )
  }

  return (
    <Modal opened onClose={onClose} title={`Record assessment for ${claim.number}`} size="lg">
      <Stack>
        <SegmentedControl
          value={liability}
          onChange={(value) => setLiability(value as Liability)}
          data={(['ACCEPT', 'PARTIAL', 'DECLINE'] as const).map((value) => ({ value, label: liabilityLabel[value] }))}
        />
        {liability === 'PARTIAL' && (
          <NumberInput label="Liability share (%)" min={1} max={99} value={percent} onChange={setPercent} required />
        )}
        <Group grow align="flex-start">
          {liability !== 'DECLINE' && (
            <TextInput
              label="Approved repair cost"
              value={approved}
              onChange={(event) => setApproved(event.currentTarget.value)}
              required
            />
          )}
          <TextInput
            label="New reserve"
            description={`Currently ${formatMoney(claim.money.reserve)}, paid ${formatMoney(claim.money.paid)}`}
            value={reserve}
            onChange={(event) => setReserve(event.currentTarget.value)}
            required
          />
        </Group>
        {reserveChanged && (
          <Textarea
            label="Reason for the reserve change"
            value={reserveReason}
            onChange={(event) => setReserveReason(event.currentTarget.value)}
            required
            autosize
          />
        )}
        {toAcknowledge.length > 0 && (
          <Checkbox.Group label="I have seen these warnings" value={acknowledged} onChange={setAcknowledged} required>
            <Stack gap={4} mt={4}>
              {toAcknowledge.map((warning) => (
                <Checkbox
                  key={warning.code}
                  value={warning.code}
                  label={warning.amount ? `${warning.message} ${formatMoney(warning.amount)}` : warning.message}
                />
              ))}
            </Stack>
          </Checkbox.Group>
        )}
        <Textarea label="Notes (optional)" value={notes} onChange={(event) => setNotes(event.currentTarget.value)} autosize />
        {conflict && <ConflictAlert problem={conflict.problem} onReload={() => void reload()} />}
        {otherError && (
          <Alert color="red" variant="light">
            {otherError.message}
          </Alert>
        )}
        <Group justify="flex-end">
          <Button variant="default" onClick={onClose}>
            Cancel
          </Button>
          <Button onClick={submit} disabled={!canSubmit} loading={record.isPending}>
            Record assessment
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}
