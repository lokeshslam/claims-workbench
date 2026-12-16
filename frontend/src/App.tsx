import { Anchor, AppShell, Group, Title } from '@mantine/core'
import { Link, Navigate, Route, Routes } from 'react-router'
import { CaseloadPage } from './features/caseload/CaseloadPage'
import { ClaimPage } from './features/claim/ClaimPage'
import { AdjusterPicker } from './shared/AdjusterPicker'
import { BackendStatus } from './shared/BackendStatus'

export default function App() {
  return (
    <AppShell header={{ height: 56 }} padding="md">
      <AppShell.Header>
        <Group h="100%" px="md" justify="space-between">
          <Anchor component={Link} to="/claims" underline="never" c="inherit">
            <Title order={3}>Claims Workbench</Title>
          </Anchor>
          <Group gap="lg">
            <AdjusterPicker />
            <BackendStatus />
          </Group>
        </Group>
      </AppShell.Header>
      <AppShell.Main>
        <Routes>
          <Route path="/" element={<Navigate to="/claims" replace />} />
          <Route path="/claims" element={<CaseloadPage />} />
          <Route path="/claims/:claimId" element={<ClaimPage />} />
        </Routes>
      </AppShell.Main>
    </AppShell>
  )
}
