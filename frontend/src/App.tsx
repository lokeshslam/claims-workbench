import { Anchor, AppShell, Burger, Group, Title } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'
import { Link, Navigate, Route, Routes } from 'react-router'
import { CaseloadMenu } from './features/caseload/CaseloadMenu'
import { CaseloadPage } from './features/caseload/CaseloadPage'
import { ClaimPage } from './features/claim/ClaimPage'
import { AdjusterPicker } from './shared/AdjusterPicker'
import { BackendDownBanner } from './shared/BackendDownBanner'

/** Header with the name and "Working as"; a menu of caseload views on the left, folded on narrow screens. */
export default function App() {
  const [menuOpen, { toggle: toggleMenu, close: closeMenu }] = useDisclosure()

  return (
    <AppShell
      header={{ height: 56 }}
      navbar={{ width: 220, breakpoint: 'sm', collapsed: { mobile: !menuOpen } }}
      padding="md"
    >
      <AppShell.Header>
        <Group h="100%" px="md" justify="space-between">
          <Group gap="sm">
            <Burger opened={menuOpen} onClick={toggleMenu} hiddenFrom="sm" size="sm" aria-label="Menu" />
            <Anchor component={Link} to="/claims" underline="never">
              <Title order={3} c="blue.8">
                ProtectYou
              </Title>
            </Anchor>
          </Group>
          <AdjusterPicker />
        </Group>
      </AppShell.Header>
      <AppShell.Navbar p="xs">
        <CaseloadMenu onNavigate={closeMenu} />
      </AppShell.Navbar>
      <AppShell.Main>
        <BackendDownBanner />
        <Routes>
          <Route path="/" element={<Navigate to="/claims" replace />} />
          <Route path="/claims" element={<CaseloadPage />} />
          <Route path="/claims/:claimId" element={<ClaimPage />} />
        </Routes>
      </AppShell.Main>
    </AppShell>
  )
}
