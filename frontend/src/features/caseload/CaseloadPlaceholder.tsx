import { Anchor, Stack, Text, Title } from '@mantine/core'
import { Link } from 'react-router'

/** Stands in for the caseload until slice 6 builds it. */
export function CaseloadPlaceholder() {
  return (
    <Stack gap="xs">
      <Title order={2}>Caseload</Title>
      <Text c="dimmed">The caseload list isn't built yet. Until then, open the demo claim directly:</Text>
      <Anchor component={Link} to="/claims/12">
        MC-2026-0012 · Rohan Iyer
      </Anchor>
    </Stack>
  )
}
