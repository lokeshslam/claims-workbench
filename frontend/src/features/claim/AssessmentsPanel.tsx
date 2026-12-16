import { Alert, Badge, Button, Group, Loader, SimpleGrid, Stack, Text } from '@mantine/core'
import { formatDateTime, formatMoney } from '../../shared/format'
import { liabilityLabel } from '../../shared/labels'
import { Field, Panel } from '../../shared/Panel'
import { useAssessments, type ClaimDetail } from './api'

/** The adjuster's current decision on the claim, with earlier ones listed underneath (assessments are append-only). */
export function AssessmentsPanel({ claim }: { claim: ClaimDetail }) {
  const assessments = useAssessments(claim.id)
  const [current, ...earlier] = assessments.data ?? []

  return (
    <Panel title="Assessment">
      {assessments.isPending && <Loader size="sm" aria-label="Loading assessments" />}
      {assessments.isError && (
        <Alert color="red" variant="light" title="Couldn't load assessments">
          <Button size="xs" variant="light" onClick={() => void assessments.refetch()}>
            Retry
          </Button>
        </Alert>
      )}
      {assessments.isSuccess && !current && (
        <Text size="sm" c="dimmed">
          No assessment yet
        </Text>
      )}
      {current && (
        <Stack gap="xs">
          <Group gap="xs">
            <Badge variant="light">
              {liabilityLabel[current.liability]} · {current.liabilityPercent}% liability
            </Badge>
            <Text size="xs" c="dimmed">
              {current.createdBy.name} · {formatDateTime(current.createdAt)}
            </Text>
          </Group>
          <SimpleGrid cols={2}>
            <Field label="Approved repair cost">{formatMoney(current.approvedAmount)}</Field>
            <Field label="Reserve set to">{formatMoney(current.reserveAmount)}</Field>
          </SimpleGrid>
          {current.reserveReason && <Text size="sm">Reserve: {current.reserveReason}</Text>}
          {current.notes && <Text size="sm">{current.notes}</Text>}
          {earlier.map((assessment) => (
            <Text key={assessment.id} size="xs" c="dimmed">
              Earlier: {liabilityLabel[assessment.liability]} {assessment.liabilityPercent}%, reserve{' '}
              {formatMoney(assessment.reserveAmount)} · {assessment.createdBy.name} ·{' '}
              {formatDateTime(assessment.createdAt)}
            </Text>
          ))}
        </Stack>
      )}
    </Panel>
  )
}
