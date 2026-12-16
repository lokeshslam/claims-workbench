import { AppShell, Group, Text, Title } from '@mantine/core'
import { AdjusterPicker } from './shared/AdjusterPicker'
import { BackendStatus } from './shared/BackendStatus'

export default function App() {
  return (
    <AppShell header={{ height: 56 }} padding="md">
      <AppShell.Header>
        <Group h="100%" px="md" justify="space-between">
          <Title order={3}>Claims Workbench</Title>
          <Group gap="lg">
            <AdjusterPicker />
            <BackendStatus />
          </Group>
        </Group>
      </AppShell.Header>
      <AppShell.Main>
        <Text c="dimmed">Caseload and claim screens arrive in later slices.</Text>
      </AppShell.Main>
    </AppShell>
  )
}
