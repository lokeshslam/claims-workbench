import {
  Alert,
  Button,
  Center,
  Group,
  Loader,
  MultiSelect,
  Pagination,
  SegmentedControl,
  Select,
  Stack,
  Text,
  TextInput,
  Title,
} from '@mantine/core'
import { useDebouncedCallback, useInterval } from '@mantine/hooks'
import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { claimStatusLabel, claimTypeLabel, type ClaimStatus, type ClaimType } from '../../shared/labels'
import { readView, useCaseload, writeView, type CaseloadView } from './api'
import { ClaimsTable } from './ClaimsTable'
import { WorkloadStrip } from './WorkloadStrip'

/** The adjuster's caseload (design.md section 3). Filters, sort and page live in the URL. */
export function CaseloadPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const view = readView(searchParams)
  const caseload = useCaseload(view)
  const setView = (next: CaseloadView) => setSearchParams(writeView(next))

  // The box shows typing at once; the URL follows 300 ms after typing stops, starting from the URL as it is then.
  const [search, setSearch] = useState(view.q)
  const applySearch = useDebouncedCallback((q: string) => {
    setSearchParams((current) => writeView({ ...readView(current), q, page: 1 }))
  }, 300)

  // Re-render every 10 s so "Updated N s ago" stays true.
  const [now, setNow] = useState(() => Date.now())
  useInterval(() => setNow(Date.now()), 10_000, { autoInvoke: true })
  const secondsAgo = caseload.dataUpdatedAt ? Math.max(0, Math.round((now - caseload.dataUpdatedAt) / 1000)) : null

  return (
    <Stack>
      <Group justify="space-between">
        <Title order={2}>Caseload</Title>
        <Group gap="xs">
          {secondsAgo !== null && (
            <Text size="xs" c="dimmed">
              Updated {secondsAgo} s ago
            </Text>
          )}
          <Button size="xs" variant="subtle" onClick={() => void caseload.refetch()}>
            Refresh
          </Button>
        </Group>
      </Group>

      <WorkloadStrip assignedTo={view.assignedTo} />

      <Group align="flex-end">
        <SegmentedControl
          value={view.assignedTo}
          onChange={(value) => setView({ ...view, assignedTo: value as 'me' | 'all', page: 1 })}
          data={[
            { value: 'me', label: 'Mine' },
            { value: 'all', label: 'All' },
          ]}
        />
        <MultiSelect
          label="Stage"
          placeholder="Every stage"
          data={Object.entries(claimStatusLabel).map(([value, label]) => ({ value, label }))}
          value={view.statuses}
          onChange={(values) => setView({ ...view, statuses: values as ClaimStatus[], page: 1 })}
          clearable
          w={320}
        />
        <Select
          label="Type"
          placeholder="Any type"
          data={Object.entries(claimTypeLabel).map(([value, label]) => ({ value, label }))}
          value={view.type}
          onChange={(value) => setView({ ...view, type: value as ClaimType | null, page: 1 })}
          clearable
          w={140}
        />
        <TextInput
          label="Search"
          placeholder="Claim number or claimant"
          value={search}
          onChange={(event) => {
            setSearch(event.currentTarget.value)
            applySearch(event.currentTarget.value)
          }}
          w={240}
        />
      </Group>

      {caseload.isPending && (
        <Center py="xl">
          <Loader aria-label="Loading caseload" />
        </Center>
      )}
      {caseload.isError && (
        <Alert color="red" title="Couldn't load the caseload">
          <Button size="xs" onClick={() => void caseload.refetch()}>
            Retry
          </Button>
        </Alert>
      )}
      {caseload.isSuccess && caseload.data.items.length === 0 && (
        <Alert color="gray" title="No claims match these filters">
          <Button
            size="xs"
            variant="light"
            onClick={() => {
              applySearch.cancel()
              setSearch('')
              setSearchParams(new URLSearchParams())
            }}
          >
            Clear filters
          </Button>
        </Alert>
      )}
      {caseload.isSuccess && caseload.data.items.length > 0 && (
        <>
          <ClaimsTable
            claims={caseload.data.items}
            sort={view.sort}
            onSort={(sort) => setView({ ...view, sort, page: 1 })}
            showAdjuster={view.assignedTo === 'all'}
          />
          {caseload.data.totalPages > 1 && (
            <Pagination total={caseload.data.totalPages} value={view.page} onChange={(page) => setView({ ...view, page })} />
          )}
        </>
      )}
    </Stack>
  )
}
