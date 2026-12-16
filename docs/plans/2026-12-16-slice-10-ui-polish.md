# Slice 10: UI Polish — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make the app look like a product. Rename it ProtectYou; add a left menu of saved caseload views; replace the workload strip and the Stage dropdown with clickable stage tiles and money tiles; and show the backend's status only when it is down. These come from the user's review after slice 9; the design is in design.md section 3, "Layout".

**Architecture:** frontend only, no backend or contract change.
- **Menu:** saved views are just caseload URLs (`readView`/`writeView`), so the menu needs no new state.
- **Tiles:** they read the existing workload query, and set the caseload's stage filter through the same URL.
- **Banner:** the health check moves from a permanent header badge into a banner that renders only on failure.

**Tech stack:** as before. **No new dependencies.** Checked before writing this plan:
- **Mantine 9.9** exports `NavLink`, `Burger`, `AppShell.Navbar`, `UnstyledButton`, `SimpleGrid`, `Paper` and `Alert`, and `@mantine/hooks` exports `useDisclosure`.
- **Accessible names:** a `<section>` with an `aria-label` is found by role `region`, which the existing workload test already relies on.

**Design choices made with the mockups** (the user's choices):
- **Layout:** option A, a slim header and a menu of saved views.
- **Widgets:** option B, clickable stage tiles and money tiles.
- **Stage filter:** option A, remove the Stage box so the tiles are the stage filter.
- **Backend status:** shown only when the backend is down.

## Global constraints

- **App name:** "ProtectYou", in the header and the browser tab title.
- **Saved views,** in this order:

  | Item | URL |
  |---|---|
  | My caseload | `/claims` |
  | All claims | `/claims?assignedTo=all` |
  | Awaiting info | `/claims?status=AWAITING_INFO` |
  | Ready to settle | `/claims?status=APPROVED` |

  An item is highlighted (`aria-current="page"`) when the caseload shows its owner and stages, whatever the search, type, sort or page. Nothing is highlighted on a claim page.
- **Stage tiles:** all seven stages in lifecycle order, with Declined and Closed greyed. Each tile is a button named "<Stage>, N claims" (or "1 claim"), with `aria-pressed`. Clicking filters to that stage; clicking the selected tile returns to every active stage.
- **Money tiles:** Outstanding and Potential, with the first currency large (INR when present; the API sends INR first) and each other currency on its own smaller line. Never summed.
- **Kept from slice 6:** the tiles count the whole caseload (Mine or All) and ignore type and search.
- **Banner:** a red alert, "Can't reach the server", shown only while `/actuator/health` fails; nothing while it succeeds.
- **Way of working:** each task adds its journal entry before asking to commit.

**Expected test counts:** frontend 59 → 63; backend unchanged at 147. **Estimate:** 35 min.

---

### Task 1: App shell: name, side menu and backend-down banner

**Files:**
- Modify: `frontend/index.html` (title)
- Modify: `frontend/src/features/caseload/api.ts` (`sameStages`)
- Create: `frontend/src/features/caseload/CaseloadMenu.tsx`
- Create: `frontend/src/features/caseload/CaseloadMenu.test.tsx`
- Create: `frontend/src/shared/BackendDownBanner.tsx`
- Create: `frontend/src/shared/BackendDownBanner.test.tsx`
- Delete: `frontend/src/shared/BackendStatus.tsx`, `frontend/src/shared/BackendStatus.test.tsx`
- Modify: `frontend/src/App.tsx`

**Interfaces:**
- **Consumes:** `readView`, `writeView`, `ACTIVE_STATUSES` and `CaseloadView` from `features/caseload/api.ts`.
- **Produces:**
  - `sameStages(a, b): boolean`
  - `CaseloadMenu({ onNavigate? })`
  - `BackendDownBanner()`

- [ ] **Step 1: Write the failing tests**

Create `frontend/src/features/caseload/CaseloadMenu.test.tsx`:

```tsx
import { screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../../test/render'
import { CaseloadMenu } from './CaseloadMenu'

const link = (name: string) => screen.getByRole('link', { name })

describe('CaseloadMenu', () => {
  it('links each saved view of the caseload', () => {
    renderWithProviders(<CaseloadMenu />, { route: '/claims' })

    expect(link('My caseload')).toHaveAttribute('href', '/claims')
    expect(link('All claims')).toHaveAttribute('href', '/claims?assignedTo=all')
    expect(link('Awaiting info')).toHaveAttribute('href', '/claims?status=AWAITING_INFO')
    expect(link('Ready to settle')).toHaveAttribute('href', '/claims?status=APPROVED')
  })

  it('marks the view the caseload shows, whatever its search, sort or page', () => {
    renderWithProviders(<CaseloadMenu />, { route: '/claims?status=APPROVED&q=iyer&sort=outstanding,asc&page=2' })

    expect(link('Ready to settle')).toHaveAttribute('aria-current', 'page')
    expect(link('My caseload')).not.toHaveAttribute('aria-current')
  })

  it('marks no view on a claim page', () => {
    renderWithProviders(<CaseloadMenu />, { route: '/claims/12' })

    for (const name of ['My caseload', 'All claims', 'Awaiting info', 'Ready to settle']) {
      expect(link(name)).not.toHaveAttribute('aria-current')
    }
  })
})
```

Create `frontend/src/shared/BackendDownBanner.test.tsx`:

```tsx
import { screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../test/render'
import { server } from '../test/server'
import { BackendDownBanner } from './BackendDownBanner'

describe('BackendDownBanner', () => {
  it('shows nothing while the backend is up', async () => {
    let checked = false
    server.use(
      http.get('/actuator/health', () => {
        checked = true
        return HttpResponse.json({ status: 'UP' })
      }),
    )

    renderWithProviders(<BackendDownBanner />)

    await waitFor(() => expect(checked).toBe(true))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('warns when the backend reports itself down', async () => {
    server.use(http.get('/actuator/health', () => HttpResponse.json({ status: 'DOWN' }, { status: 503 })))

    renderWithProviders(<BackendDownBanner />)

    expect(await screen.findByRole('alert')).toHaveTextContent("Can't reach the server")
  })

  it('warns when the backend cannot be reached', async () => {
    server.use(http.get('/actuator/health', () => HttpResponse.error()))

    renderWithProviders(<BackendDownBanner />)

    expect(await screen.findByRole('alert')).toHaveTextContent("Can't reach the server")
  })
})
```

Delete `frontend/src/shared/BackendStatus.test.tsx`; its three tests are replaced by the three above.

Run: `cd frontend && npm test`

Expected: FAIL. `./CaseloadMenu` and `./BackendDownBanner` can't be resolved.

- [ ] **Step 2: Saved views share one stage comparison**

In `features/caseload/api.ts`, add above `writeView`:

```ts
/** Whether two stage lists hold the same stages, in any order. */
export function sameStages(a: ClaimStatus[], b: ClaimStatus[]): boolean {
  return a.length === b.length && a.every((stage) => b.includes(stage))
}
```

In `writeView`, replace

```ts
  const defaultStatuses =
    view.statuses.length === ACTIVE_STATUSES.length && ACTIVE_STATUSES.every((s) => view.statuses.includes(s))
  if (!defaultStatuses) params.set('status', view.statuses.join(','))
```

with

```ts
  if (!sameStages(view.statuses, ACTIVE_STATUSES)) params.set('status', view.statuses.join(','))
```

- [ ] **Step 3: The menu**

Create `frontend/src/features/caseload/CaseloadMenu.tsx`:

```tsx
import { NavLink, Text } from '@mantine/core'
import { Link, useLocation } from 'react-router'
import { ACTIVE_STATUSES, readView, sameStages, writeView, type CaseloadView } from './api'

const VIEWS: { label: string; view: Pick<CaseloadView, 'assignedTo' | 'statuses'> }[] = [
  { label: 'My caseload', view: { assignedTo: 'me', statuses: ACTIVE_STATUSES } },
  { label: 'All claims', view: { assignedTo: 'all', statuses: ACTIVE_STATUSES } },
  { label: 'Awaiting info', view: { assignedTo: 'me', statuses: ['AWAITING_INFO'] } },
  { label: 'Ready to settle', view: { assignedTo: 'me', statuses: ['APPROVED'] } },
]

/** The view's URL: everything else at its default, so the link always opens the plain view. */
function href(view: Pick<CaseloadView, 'assignedTo' | 'statuses'>): string {
  const search = writeView({ ...readView(new URLSearchParams()), ...view }).toString()
  return search ? `/claims?${search}` : '/claims'
}

/**
 * Saved views of the caseload (design.md section 3). A view is current when the caseload shows its owner and
 * stages; search, type, sort and page don't change that. On a claim page, no view is current.
 */
export function CaseloadMenu({ onNavigate }: { onNavigate?: () => void }) {
  const location = useLocation()
  const current = location.pathname === '/claims' ? readView(new URLSearchParams(location.search)) : null

  return (
    <nav aria-label="Claims">
      <Text size="xs" fw={600} c="dimmed" tt="uppercase" px="sm" mb={4}>
        Claims
      </Text>
      {VIEWS.map(({ label, view }) => {
        const active =
          current !== null && current.assignedTo === view.assignedTo && sameStages(current.statuses, view.statuses)
        return (
          <NavLink
            key={label}
            component={Link}
            to={href(view)}
            label={label}
            active={active}
            aria-current={active ? 'page' : undefined}
            onClick={onNavigate}
          />
        )
      })}
    </nav>
  )
}
```

- [ ] **Step 4: The banner**

Create `frontend/src/shared/BackendDownBanner.tsx`:

```tsx
import { Alert } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import { getJson } from '../api/client'

/**
 * Shown only while the backend can't be reached (design.md section 3): a single explanation when every panel
 * fails at once. Checks every 15 s and disappears by itself once the backend answers.
 */
export function BackendDownBanner() {
  const health = useQuery({
    queryKey: ['health'],
    queryFn: ({ signal }) => getJson<{ status: string }>('/actuator/health', signal),
    refetchInterval: 15_000,
  })

  if (!health.isError) return null
  return (
    <Alert color="red" variant="filled" title="Can't reach the server" mb="md">
      Retrying every 15 seconds. This message goes away once the server answers.
    </Alert>
  )
}
```

Delete `frontend/src/shared/BackendStatus.tsx`.

- [ ] **Step 5: The shell**

In `frontend/index.html`, change `<title>Claims Workbench</title>` to `<title>ProtectYou</title>`.

Replace `frontend/src/App.tsx` with:

```tsx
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
```

- [ ] **Step 6: Run tests, build and lint**

Run: `cd frontend && npm test && npm run build && ./node_modules/.bin/oxlint`

Expected: `Tests  62 passed (62)` (59, less the 3 badge tests, plus 3 menu and 3 banner tests); `✓ built in …`; and lint exits 0 with no warnings.

- [ ] **Step 7: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add -A frontend JOURNAL.md
git commit -m "Rename the app ProtectYou, add a menu of caseload views, and show the backend only when it is down"
```

---

### Task 2: Stage tiles and money tiles, replacing the strip and the Stage box

**Files:**
- Create: `frontend/src/features/caseload/WorkloadTiles.tsx`
- Delete: `frontend/src/features/caseload/WorkloadStrip.tsx`
- Modify: `frontend/src/features/caseload/CaseloadPage.tsx` (tiles in, Stage box out)
- Modify: `frontend/src/features/caseload/Caseload.test.tsx` (the workload test becomes two tile tests)
- Modify: `README.md` (wording)

**Interfaces:**
- **Consumes:** `useWorkload(assignedTo)`, `ACTIVE_STATUSES`; `formatMoney` and `MoneyValue` from `shared/format.ts`; `claimStatusLabel` and `ClaimStatus` from `shared/labels.ts`.
- **Produces:** `WorkloadTiles({ assignedTo, selectedStage, onSelectStage })`.

- [ ] **Step 1: Write the failing tests**

In `Caseload.test.tsx`, replace the test `it('shows the workload: claims per stage and totals for each currency', …)` with:

```tsx
  it('shows a tile per stage and the exposure in each currency', async () => {
    serve()
    renderCaseload()

    const workload = await screen.findByRole('region', { name: 'Workload' })
    expect(within(workload).getByRole('button', { name: 'Under review, 6 claims' })).toBeInTheDocument()
    expect(within(workload).getByRole('button', { name: 'Closed, 1 claim' })).toBeInTheDocument()
    expect(within(workload).getByText('₹12,40,000')).toBeInTheDocument()
    expect(within(workload).getByText('₹58,00,000')).toBeInTheDocument()
    expect(within(workload).getByText(/^SGD\s4,200$/)).toBeInTheDocument()
    expect(within(workload).getByText(/^SGD\s18,000$/)).toBeInTheDocument()
  })

  it('filters to a stage from its tile, and back to every active stage on a second click', async () => {
    const user = userEvent.setup()
    const requests = serve()
    renderCaseload()
    const tile = await screen.findByRole('button', { name: 'Awaiting info, 3 claims' })

    await user.click(tile)
    await waitFor(() => expect(requests.at(-1)?.get('status')).toBe('AWAITING_INFO'))
    expect(tile).toHaveAttribute('aria-pressed', 'true')

    await user.click(tile)
    await waitFor(() => expect(requests.at(-1)?.get('status')).toBe('OPEN,UNDER_REVIEW,AWAITING_INFO,APPROVED,SETTLED'))
    expect(tile).toHaveAttribute('aria-pressed', 'false')
  })
```

The `workload` fixture already has all seven stages and the INR and SGD totals these tests read.

Run: `cd frontend && npm test`

Expected: FAIL. No buttons named "Under review, 6 claims" or "Awaiting info, 3 claims" exist yet.

- [ ] **Step 2: The tiles**

Create `frontend/src/features/caseload/WorkloadTiles.tsx`:

```tsx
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
```

Delete `frontend/src/features/caseload/WorkloadStrip.tsx`.

- [ ] **Step 3: The page: tiles in, Stage box out**

In `CaseloadPage.tsx`:
- Remove `MultiSelect` from the `@mantine/core` import.
- Change the labels import to `import { claimTypeLabel, type ClaimStatus, type ClaimType } from '../../shared/labels'`.
- Change `import { readView, useCaseload, writeView, type CaseloadView } from './api'` to `import { ACTIVE_STATUSES, readView, useCaseload, writeView, type CaseloadView } from './api'`.
- Replace `import { WorkloadStrip } from './WorkloadStrip'` with `import { WorkloadTiles } from './WorkloadTiles'`.
- Replace `<WorkloadStrip assignedTo={view.assignedTo} />` with:

```tsx
      <WorkloadTiles
        assignedTo={view.assignedTo}
        selectedStage={view.statuses.length === 1 ? view.statuses[0] : null}
        onSelectStage={(stage: ClaimStatus | null) =>
          setView({ ...view, statuses: stage ? [stage] : ACTIVE_STATUSES, page: 1 })
        }
      />
```

- Delete the whole `<MultiSelect label="Stage" … />` element.

- [ ] **Step 4: README wording**

In `README.md`:
- **"What it does" table, caseload row:** replace "Counts per stage and totals per currency" with "A clickable tile per stage with its count, and money tiles per currency".
- **Walkthrough step 1:** replace "under the workload strip" with "under the stage and money tiles".
- **"Also worth trying", caseload item:** replace with:

  ```markdown
  - **Caseload:** use the side menu's views (All claims, Awaiting info, Ready to settle), click a stage tile to filter to that stage and again to clear it, search for "iyer", and sort by Outstanding. The URL keeps the view, so Back and bookmarks work.
  ```

- [ ] **Step 5: Run tests, build and lint**

Run: `cd frontend && npm test && npm run build && ./node_modules/.bin/oxlint`

Expected: `Tests  63 passed (63)`, `✓ built in …`, and lint exits 0 with no warnings.

- [ ] **Step 6: Check it in the browser**

With the backend and frontend running, open http://localhost:5173 as Ananya Rao and check that:
- **Header and tab:** they say ProtectYou, and there's no "Backend UP" badge.
- **Menu:** "My caseload" is highlighted, and clicking "Ready to settle" highlights it and shows only Approved claims.
- **Tiles:** clicking a stage tile filters the list and highlights the tile, and clicking it again clears the filter. Declined and Closed are greyed.
- **Money tiles:** they show INR large. On All, SGD and AED appear on lines of their own.
- **Banner:** stopping the backend makes the red bar appear within about 15 s, and restarting it makes the bar go away.
- **Narrow window:** the menu folds behind the menu button.

- [ ] **Step 7: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add -A frontend README.md JOURNAL.md
git commit -m "Replace the workload strip and stage box with clickable stage tiles and money tiles"
```
