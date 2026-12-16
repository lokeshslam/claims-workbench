import { Alert, Button, Text } from '@mantine/core'
import type { ProblemDetail } from '../../api/client'
import { formatDateTime } from '../../shared/format'

/** Shown inside a dialog when the claim changed since it was opened (409 STALE_VERSION). Typed input stays. */
export function ConflictAlert({ problem, onReload }: { problem: ProblemDetail | undefined; onReload: () => void }) {
  return (
    <Alert color="orange" title="This claim was changed since you opened it">
      <Text size="sm">
        Changed by {String(problem?.changedBy ?? 'someone else')}
        {problem?.changedAt ? ` at ${formatDateTime(String(problem.changedAt))}` : ''}. Reload to see the latest
        version. What you typed is kept.
      </Text>
      <Button size="xs" mt="xs" onClick={onReload}>
        Reload claim
      </Button>
    </Alert>
  )
}
