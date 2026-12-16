import { SimpleGrid, Text } from '@mantine/core'
import { formatDate, formatMoney } from '../../shared/format'
import { coverTypeLabel, lossTypeLabel, policyStatusLabel } from '../../shared/labels'
import { Field, Panel } from '../../shared/Panel'
import type { ClaimDetail } from './api'

export function IncidentPanel({ claim }: { claim: ClaimDetail }) {
  const { incident, claimant } = claim
  return (
    <Panel title="Incident">
      <SimpleGrid cols={{ base: 1, sm: 2 }}>
        <Field label="Date">{formatDate(incident.date)}</Field>
        <Field label="Type of loss">{lossTypeLabel[incident.lossType]}</Field>
        <Field label="Location">{incident.location}</Field>
        <Field label="Claimant">
          {[claimant.name, claimant.phone, claimant.email].filter(Boolean).join(' · ')}
        </Field>
      </SimpleGrid>
      <Text size="sm" mt="sm">
        {incident.description}
      </Text>
    </Panel>
  )
}

export function PolicyPanel({ claim }: { claim: ClaimDetail }) {
  const { policy } = claim
  return (
    <Panel title="Policy and coverage">
      <SimpleGrid cols={{ base: 1, sm: 2 }}>
        <Field label="Policy">{policy.number}</Field>
        <Field label="Holder">{policy.holderName}</Field>
        <Field label="Cover">{coverTypeLabel[policy.coverType]}</Field>
        <Field label="Status">{policyStatusLabel[policy.status]}</Field>
        <Field label="Period">
          {formatDate(policy.startDate)} – {formatDate(policy.endDate)}
        </Field>
        {policy.vehicleRegistration && <Field label="Vehicle">{policy.vehicleRegistration}</Field>}
        <Field label="Limit">{formatMoney(policy.limit)}</Field>
        <Field label="Excess">{formatMoney(policy.excess)}</Field>
      </SimpleGrid>
    </Panel>
  )
}

export function MoneyPanel({ money }: { money: ClaimDetail['money'] }) {
  return (
    <Panel title="Money">
      <SimpleGrid cols={2}>
        <Field label="Reserve">{formatMoney(money.reserve)}</Field>
        <Field label="Paid">{formatMoney(money.paid)}</Field>
        <Field label="Outstanding">{formatMoney(money.outstanding)}</Field>
        <Field label="Potential (worst case)">{formatMoney(money.potential)}</Field>
        <Field label="Latest estimate">
          {money.latestEstimate ? formatMoney(money.latestEstimate) : 'No estimate yet'}
        </Field>
      </SimpleGrid>
    </Panel>
  )
}
