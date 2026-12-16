import { Paper, SimpleGrid, Stack, Text, UnstyledButton } from '@mantine/core'
import { formatMoney, type MoneyValue } from '../../shared/format'
import { claimStatusLabel, type ClaimStatus } from '../../shared/labels'
import { useWorkload } from './api'

const CLOSED_STAGES: ClaimStatus[] = ['DECLINED', 'CLOSED']

interface WorkloadTilesProps {
  assignedTo: 'me' | 'all'
  /** The stage the caseload is filtered to, or null when it shows every active stage. */
  selectedStage: ClaimStatus | null
  onSelectStage: (stage: ClaimStatus | null) => void
}

/**
 * The caseload's widgets (design.md section 3). A tile per stage filters the list to that stage; clicking the
 * selected tile goes back to every active stage. Money is shown per currency and never added across currencies
 * (ADR 0004). Counts cover the whole caseload, Mine or All, whatever the type and search filters.
 */
export function WorkloadTiles({ assignedTo, selectedStage, onSelectStage }: WorkloadTilesProps) {
  const workload = useWorkload(assignedTo)
  if (!workload.isSuccess) return null
  const { byStatus, totals } = workload.data

  return (
    <Stack gap="xs" component="section" aria-label="Workload">
      <SimpleGrid cols={{ base: 2, sm: 4, lg: 7 }} spacing="xs">
        {byStatus.map(({ status, count }) => {
          const selected = selectedStage === status
          const closed = CLOSED_STAGES.includes(status)
          return (
            <UnstyledButton
              key={status}
              aria-pressed={selected}
              aria-label={`${claimStatusLabel[status]}, ${count} ${count === 1 ? 'claim' : 'claims'}`}
              onClick={() => onSelectStage(selected ? null : status)}
            >
              <Paper
                withBorder
                p="sm"
                radius="md"
                bg={selected ? 'blue.0' : closed ? 'gray.0' : undefined}
                style={{
                  borderColor: selected ? 'var(--mantine-color-blue-6)' : undefined,
                  borderStyle: closed && !selected ? 'dashed' : undefined,
                }}
              >
                <Text size="xs" c={selected ? 'blue.7' : 'dimmed'}>
                  {claimStatusLabel[status]}
                </Text>
                <Text size="xl" fw={600} c={selected ? 'blue.7' : closed ? 'dimmed' : undefined}>
                  {count}
                </Text>
              </Paper>
            </UnstyledButton>
          )
        })}
      </SimpleGrid>
      <SimpleGrid cols={{ base: 1, sm: 2 }} spacing="xs">
        <MoneyTile label="Outstanding" amounts={totals.map((total) => total.outstanding)} />
        <MoneyTile label="Potential" amounts={totals.map((total) => total.potential)} />
      </SimpleGrid>
    </Stack>
  )
}

/** The first currency large (the API sends INR first), each other currency on its own line beneath. */
function MoneyTile({ label, amounts }: { label: string; amounts: MoneyValue[] }) {
  const [main, ...others] = amounts
  return (
    <Paper withBorder p="sm" radius="md">
      <Text size="xs" c="dimmed">
        {label}
      </Text>
      <Text size="xl" fw={600}>
        {main ? formatMoney(main) : '–'}
      </Text>
      {others.map((amount) => (
        <Text key={amount.currency} size="sm" c="dimmed">
          {formatMoney(amount)}
        </Text>
      ))}
    </Paper>
  )
}
