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
