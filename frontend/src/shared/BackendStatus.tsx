import { Badge } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import { getJson } from '../api/client'

interface Health {
  status: string
}

/** Header badge showing whether the backend and its database are reachable. Checks every 15 s. */
export function BackendStatus() {
  const health = useQuery({
    queryKey: ['health'],
    queryFn: ({ signal }) => getJson<Health>('/actuator/health', signal),
    refetchInterval: 15_000,
  })

  if (health.isPending) return <Badge color="gray" variant="light">Checking backend…</Badge>
  if (health.isError) return <Badge color="red" variant="light">Backend unavailable</Badge>
  return <Badge color="green" variant="light">{`Backend ${health.data.status}`}</Badge>
}
