import { Badge, Card, Group, Stack, Text } from '@mantine/core'
import { formatMoney } from '../../shared/format'
import { claimStatusLabel } from '../../shared/labels'
import { useWorkload } from './api'

/** Claims per stage, and exposure per currency, never added across currencies (ADR 0004). Ignores the filters. */
export function WorkloadStrip({ assignedTo }: { assignedTo: 'me' | 'all' }) {
  const workload = useWorkload(assignedTo)
  if (!workload.isSuccess) return null

  return (
    <Card withBorder padding="sm" component="section" aria-label="Workload">
      <Stack gap={6}>
        <Group gap="xs">
          {workload.data.byStatus
            .filter((stage) => stage.count > 0)
            .map((stage) => (
              <Badge key={stage.status} variant="light" color="gray">
                {claimStatusLabel[stage.status]} {stage.count}
              </Badge>
            ))}
        </Group>
        {workload.data.totals.map((total) => (
          <Text key={total.currency} size="sm">
            {`Outstanding ${formatMoney(total.outstanding)} · Potential ${formatMoney(total.potential)} · ${total.claims} ${total.claims === 1 ? 'claim' : 'claims'}`}
          </Text>
        ))}
      </Stack>
    </Card>
  )
}
