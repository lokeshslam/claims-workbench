import { Alert, Button, Group, Modal, Stack, Text, TextInput, Textarea } from '@mantine/core'
import { useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '../../api/client'
import { formatDateTime, formatMoney } from '../../shared/format'
import { stageActionLabel, type ClaimStatus } from '../../shared/labels'
import { claimQuery, useMoveClaim, type ClaimDetail } from './api'

interface StageDialogProps {
  claim: ClaimDetail
  target: ClaimStatus
  onClose: () => void
}

/**
 * Confirms a stage change. The claim version is captured when the dialog opens, which is the version the adjuster
 * decided on, so a change someone else makes meanwhile is caught (ADR 0015). On a conflict the typed input stays.
 */
export function StageDialog({ claim, target, onClose }: StageDialogProps) {
  const queryClient = useQueryClient()
  const move = useMoveClaim(claim.id)
  const [version, setVersion] = useState(claim.version)
  const [reason, setReason] = useState('')
  const [amount, setAmount] = useState((claim.money.payable ?? claim.money.outstanding).amount)
  const [payee, setPayee] = useState(claim.repairer?.name ?? claim.claimant.name)

  const action = stageActionLabel(claim.status, target)
  const settling = target === 'SETTLED'
  const reasonRequired = target === 'DECLINED' || (claim.status === 'CLOSED' && target === 'UNDER_REVIEW')
  const conflict = move.error instanceof ApiError && move.error.code === 'STALE_VERSION' ? move.error : null
  const otherError = move.error && !conflict ? move.error : null
  const canConfirm =
    !move.isPending &&
    !conflict &&
    (!reasonRequired || reason.trim() !== '') &&
    (!settling || (amount.trim() !== '' && payee.trim() !== ''))

  async function reload() {
    const fresh = await queryClient.fetchQuery({ ...claimQuery(claim.id), staleTime: 0 })
    setVersion(fresh.version)
    move.reset()
  }

  function confirm() {
    move.mutate(
      {
        to: target,
        reason: reason.trim() === '' ? null : reason.trim(),
        payment: settling ? { amount: amount.trim(), payee: payee.trim() } : null,
        version,
      },
      { onSuccess: onClose },
    )
  }

  return (
    <Modal opened onClose={onClose} title={`${action} ${claim.number}`}>
      <Stack>
        {settling && (
          <Group grow align="flex-start">
            <TextInput
              label="Payment amount"
              description={`Outstanding ${formatMoney(claim.money.outstanding)}`}
              value={amount}
              onChange={(event) => setAmount(event.currentTarget.value)}
              required
            />
            <TextInput label="Payee" value={payee} onChange={(event) => setPayee(event.currentTarget.value)} required />
          </Group>
        )}
        <Textarea
          label={reasonRequired ? 'Reason' : 'Note (optional)'}
          required={reasonRequired}
          value={reason}
          onChange={(event) => setReason(event.currentTarget.value)}
          autosize
          minRows={2}
        />
        {conflict && (
          <Alert color="orange" title="This claim was changed since you opened it">
            <Text size="sm">
              Changed by {String(conflict.problem?.changedBy ?? 'someone else')}
              {conflict.problem?.changedAt ? ` at ${formatDateTime(String(conflict.problem.changedAt))}` : ''}. Reload
              to see the latest version. What you typed is kept.
            </Text>
            <Button size="xs" mt="xs" onClick={() => void reload()}>
              Reload claim
            </Button>
          </Alert>
        )}
        {otherError && (
          <Alert color="red" variant="light">
            {otherError.message}
          </Alert>
        )}
        <Group justify="flex-end">
          <Button variant="default" onClick={onClose}>
            Cancel
          </Button>
          <Button
            onClick={confirm}
            disabled={!canConfirm}
            loading={move.isPending}
            color={target === 'DECLINED' ? 'red' : undefined}
          >
            {action}
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}
