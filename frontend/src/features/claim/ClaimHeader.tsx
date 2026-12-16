import { Badge, Button, Card, Group, Stack, Text, Title } from '@mantine/core'
import { useState } from 'react'
import { formatDateTime } from '../../shared/format'
import { claimStatusLabel, claimTypeLabel, marketLabel, stageActionLabel } from '../../shared/labels'
import type { ClaimStatus } from '../../shared/labels'
import type { ClaimDetail } from './api'
import { StageDialog } from './StageDialog'

/** Claim identity and the stages it can move to. Blocked moves are disabled, with their reason as visible text. */
export function ClaimHeader({ claim }: { claim: ClaimDetail }) {
  const [target, setTarget] = useState<ClaimStatus | null>(null)
  const blocked = claim.nextStages.filter((stage) => !stage.allowed)

  return (
    <Card withBorder padding="md">
      <Group justify="space-between" align="flex-start">
        <Stack gap={4}>
          <Group gap="sm">
            <Title order={2}>{claim.number}</Title>
            <Badge variant="light">{claimStatusLabel[claim.status]}</Badge>
          </Group>
          <Text size="sm" c="dimmed">
            {claim.claimant.name} · {claimTypeLabel[claim.type]} · {marketLabel[claim.market]} · Adjuster{' '}
            {claim.assignedAdjuster.name} · Reported {formatDateTime(claim.reportedAt)}
          </Text>
        </Stack>
        <Group gap="xs">
          {claim.nextStages.map((stage) => (
            <Button
              key={stage.to}
              disabled={!stage.allowed}
              variant={stage.to === 'DECLINED' ? 'outline' : 'filled'}
              color={stage.to === 'DECLINED' ? 'red' : undefined}
              onClick={() => setTarget(stage.to)}
            >
              {stageActionLabel(claim.status, stage.to)}
            </Button>
          ))}
        </Group>
      </Group>
      {blocked.map((stage) => (
        <Text key={stage.to} size="sm" c="dimmed" ta="right" mt="xs">
          {stageActionLabel(claim.status, stage.to)}: {stage.blockedReason}
        </Text>
      ))}
      {target && <StageDialog claim={claim} target={target} onClose={() => setTarget(null)} />}
    </Card>
  )
}
