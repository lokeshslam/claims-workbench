import { Anchor, Badge, Table, Text, UnstyledButton } from '@mantine/core'
import { Link, useLocation, useNavigate } from 'react-router'
import { formatDate, formatMoney } from '../../shared/format'
import { claimStatusLabel, claimTypeLabel } from '../../shared/labels'
import type { ClaimSummary } from './api'

const SORTABLE = [
  { field: 'incidentDate', label: 'Incident' },
  { field: 'age', label: 'Age' },
  { field: 'outstanding', label: 'Outstanding' },
  { field: 'potential', label: 'Potential' },
] as const

interface ClaimsTableProps {
  claims: ClaimSummary[]
  sort: string
  onSort: (sort: string) => void
  /** In the All view, rows belong to different adjusters. */
  showAdjuster: boolean
}

/**
 * Caseload rows. A row opens its claim; a sortable header sorts descending, then flips when clicked again.
 * The claim is opened with the caseload's filters in its state, so the claim page's back link returns to them.
 */
export function ClaimsTable({ claims, sort, onSort, showAdjuster }: ClaimsTableProps) {
  const navigate = useNavigate()
  const fromCaseload = { caseloadSearch: useLocation().search }
  const [sortField, direction] = sort.split(',')

  return (
    <Table highlightOnHover>
      <Table.Thead>
        <Table.Tr>
          <Table.Th>Claim</Table.Th>
          <Table.Th>Claimant</Table.Th>
          <Table.Th>Type</Table.Th>
          <Table.Th>Stage</Table.Th>
          {showAdjuster && <Table.Th>Adjuster</Table.Th>}
          {SORTABLE.map(({ field, label }) => {
            const active = sortField === field
            const next = active && direction === 'desc' ? `${field},asc` : `${field},desc`
            return (
              <Table.Th key={field} aria-sort={active ? (direction === 'asc' ? 'ascending' : 'descending') : undefined}>
                <UnstyledButton onClick={() => onSort(next)} fw={600} fz="sm">
                  {label} {active ? (direction === 'asc' ? '▲' : '▼') : ''}
                </UnstyledButton>
              </Table.Th>
            )
          })}
          <Table.Th>Warnings</Table.Th>
        </Table.Tr>
      </Table.Thead>
      <Table.Tbody>
        {claims.map((claim) => (
          <Table.Tr
            key={claim.id}
            style={{ cursor: 'pointer' }}
            onClick={() => navigate(`/claims/${claim.id}`, { state: fromCaseload })}
          >
            <Table.Td>
              <Anchor
                component={Link}
                to={`/claims/${claim.id}`}
                state={fromCaseload}
                onClick={(event) => event.stopPropagation()}
              >
                {claim.number}
              </Anchor>
            </Table.Td>
            <Table.Td>{claim.claimantName}</Table.Td>
            <Table.Td>{claimTypeLabel[claim.type]}</Table.Td>
            <Table.Td>
              <Badge variant="light">{claimStatusLabel[claim.status]}</Badge>
            </Table.Td>
            {showAdjuster && <Table.Td>{claim.assignedAdjuster.name}</Table.Td>}
            <Table.Td>{formatDate(claim.incidentDate)}</Table.Td>
            <Table.Td>{claim.ageDays} d</Table.Td>
            <Table.Td>{formatMoney(claim.outstanding)}</Table.Td>
            <Table.Td>{formatMoney(claim.potential)}</Table.Td>
            <Table.Td>
              {claim.warningCount > 0 ? (
                <Badge
                  color="orange"
                  variant="light"
                  aria-label={`${claim.warningCount} warning${claim.warningCount === 1 ? '' : 's'}`}
                >
                  {claim.warningCount}
                </Badge>
              ) : (
                <Text size="sm" c="dimmed">
                  –
                </Text>
              )}
            </Table.Td>
          </Table.Tr>
        ))}
      </Table.Tbody>
    </Table>
  )
}
