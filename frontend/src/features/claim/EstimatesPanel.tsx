import { Alert, Badge, Button, Group, Loader, Table, Text } from '@mantine/core'
import { formatDateTime, formatMoney } from '../../shared/format'
import { Panel } from '../../shared/Panel'
import { useEstimates } from './api'

export function EstimatesPanel({ claimId }: { claimId: number }) {
  const estimates = useEstimates(claimId)

  return (
    <Panel title="Repair estimates">
      {estimates.isPending && <Loader size="sm" aria-label="Loading repair estimates" />}
      {estimates.isError && (
        <Alert color="red" variant="light" title="Couldn't load repair estimates">
          <Button size="xs" variant="light" onClick={() => void estimates.refetch()}>
            Retry
          </Button>
        </Alert>
      )}
      {estimates.isSuccess && estimates.data.length === 0 && (
        <Text size="sm" c="dimmed">
          No estimates yet
        </Text>
      )}
      {estimates.isSuccess && estimates.data.length > 0 && (
        <Table>
          <Table.Thead>
            <Table.Tr>
              <Table.Th>Received</Table.Th>
              <Table.Th>Repairer</Table.Th>
              <Table.Th>Amount</Table.Th>
              <Table.Th>Details</Table.Th>
            </Table.Tr>
          </Table.Thead>
          <Table.Tbody>
            {estimates.data.map((estimate, index) => (
              <Table.Tr key={estimate.id}>
                <Table.Td>{formatDateTime(estimate.receivedAt)}</Table.Td>
                <Table.Td>{estimate.repairer.name}</Table.Td>
                <Table.Td>
                  <Group gap="xs">
                    {formatMoney(estimate.amount)}
                    {index === 0 && (
                      <Badge size="xs" variant="light">
                        Latest
                      </Badge>
                    )}
                  </Group>
                </Table.Td>
                <Table.Td>{estimate.description}</Table.Td>
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      )}
    </Panel>
  )
}
