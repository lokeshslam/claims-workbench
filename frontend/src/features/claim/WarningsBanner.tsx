import { Alert, Stack } from '@mantine/core'
import { formatMoney } from '../../shared/format'
import type { Warning } from './api'

export function WarningsBanner({ warnings }: { warnings: Warning[] }) {
  if (warnings.length === 0) return null
  return (
    <Stack gap="xs">
      {warnings.map((warning) => (
        <Alert key={warning.code} variant="light" color={warning.severity === 'WARNING' ? 'orange' : 'blue'}>
          {warning.amount ? `${warning.message} ${formatMoney(warning.amount)}` : warning.message}
        </Alert>
      ))}
    </Stack>
  )
}
