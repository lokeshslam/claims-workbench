import { Alert, Button, Loader, Text, Timeline } from '@mantine/core'
import { formatDateTime } from '../../shared/format'
import { claimStatusLabel } from '../../shared/labels'
import { Panel } from '../../shared/Panel'
import { useHistory } from './api'

export function HistoryPanel({ claimId }: { claimId: number }) {
  const history = useHistory(claimId)

  return (
    <Panel title="History">
      {history.isPending && <Loader size="sm" aria-label="Loading history" />}
      {history.isError && (
        <Alert color="red" variant="light" title="Couldn't load history">
          <Button size="xs" variant="light" onClick={() => void history.refetch()}>
            Retry
          </Button>
        </Alert>
      )}
      {history.isSuccess && (
        <Timeline bulletSize={12} lineWidth={2}>
          {history.data.map((change) => (
            <Timeline.Item
              key={change.id}
              title={
                change.from
                  ? `${claimStatusLabel[change.from]} → ${claimStatusLabel[change.to]}`
                  : claimStatusLabel[change.to]
              }
            >
              <Text size="xs" c="dimmed">
                {change.changedBy?.name ?? 'System'} · {formatDateTime(change.changedAt)}
              </Text>
              {change.reason && <Text size="sm">{change.reason}</Text>}
            </Timeline.Item>
          ))}
        </Timeline>
      )}
    </Panel>
  )
}
