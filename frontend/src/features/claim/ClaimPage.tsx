import { Alert, Anchor, Button, Center, Grid, Loader, Stack, Text } from '@mantine/core'
import { Link, useLocation, useParams } from 'react-router'
import { ApiError } from '../../api/client'
import { AssessmentsPanel } from './AssessmentsPanel'
import { ClaimHeader } from './ClaimHeader'
import { IncidentPanel, MoneyPanel, PolicyPanel } from './DetailPanels'
import { DocumentsPanel } from './DocumentsPanel'
import { EstimatesPanel } from './EstimatesPanel'
import { HistoryPanel } from './HistoryPanel'
import { MessagesPanel } from './MessagesPanel'
import { WarningsBanner } from './WarningsBanner'
import { useClaim } from './api'

/** The claim page. The left column follows the review flow; the right keeps the money in view (design.md section 4). */
export function ClaimPage() {
  const claimId = Number(useParams().claimId)
  const validId = Number.isInteger(claimId) && claimId > 0
  const claim = useClaim(claimId, validId)

  if (!validId || (claim.error instanceof ApiError && claim.error.status === 404)) {
    return <ClaimNotFound />
  }
  if (claim.isPending) {
    return (
      <Center py="xl">
        <Loader aria-label="Loading claim" />
      </Center>
    )
  }
  if (claim.isError) {
    return (
      <Alert color="red" title="Couldn't load this claim">
        <Text size="sm" mb="xs">
          {claim.error.message}
        </Text>
        <Button size="xs" onClick={() => void claim.refetch()}>
          Retry
        </Button>
      </Alert>
    )
  }

  const data = claim.data
  return (
    <Stack>
      <BackToCaseload />
      <ClaimHeader claim={data} />
      <WarningsBanner warnings={data.warnings} />
      <Grid>
        <Grid.Col span={{ base: 12, md: 8 }}>
          <Stack>
            <IncidentPanel claim={data} />
            <PolicyPanel claim={data} />
            <EstimatesPanel claimId={data.id} />
            <DocumentsPanel claimId={data.id} />
            <AssessmentsPanel claim={data} />
            <MessagesPanel claim={data} />
            <HistoryPanel claimId={data.id} />
          </Stack>
        </Grid.Col>
        <Grid.Col span={{ base: 12, md: 4 }}>
          <MoneyPanel money={data.money} />
        </Grid.Col>
      </Grid>
    </Stack>
  )
}

function ClaimNotFound() {
  return (
    <Alert color="gray" title="Claim not found">
      <BackToCaseload />
    </Alert>
  )
}

/** Returns to the caseload as it was when this claim was opened from it, or to its default view. */
function BackToCaseload() {
  const state = useLocation().state as { caseloadSearch?: string } | null
  return (
    <Anchor component={Link} to={`/claims${state?.caseloadSearch ?? ''}`} size="sm">
      Back to the caseload
    </Anchor>
  )
}
