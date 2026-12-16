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
