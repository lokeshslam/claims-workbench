import { Group, Select, Text } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import { useEffect } from 'react'
import { getJson } from '../api/client'
import type { components } from '../api/schema'
import { useCurrentAdjuster } from './adjuster'

type Adjuster = components['schemas']['AdjusterResponse']

/** "Working as" selector. Stands in for sign-in (ADR 0008); the choice is sent as X-Adjuster-Id. */
export function AdjusterPicker() {
  const [currentId, setCurrentId] = useCurrentAdjuster()
  const adjusters = useQuery({
    queryKey: ['adjusters'],
    queryFn: ({ signal }) => getJson<Adjuster[]>('/api/v1/adjusters', signal),
    staleTime: Infinity,
  })

  const first = adjusters.data?.[0]
  useEffect(() => {
    if (currentId === null && first) setCurrentId(first.id)
  }, [currentId, first, setCurrentId])

  return (
    <Group gap="xs">
      <Text size="sm" c="dimmed">
        Working as
      </Text>
      <Select
        aria-label="Working as"
        size="xs"
        w={180}
        allowDeselect={false}
        disabled={!adjusters.isSuccess}
        placeholder={adjusters.isError ? 'Adjusters unavailable' : 'Loading…'}
        data={(adjusters.data ?? []).map((adjuster) => ({ value: String(adjuster.id), label: adjuster.name }))}
        value={currentId === null ? null : String(currentId)}
        onChange={(value) => {
          if (value !== null) setCurrentId(Number(value))
        }}
      />
    </Group>
  )
}
