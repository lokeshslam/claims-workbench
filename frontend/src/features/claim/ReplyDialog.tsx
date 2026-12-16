import { Alert, Button, Group, Modal, Stack, Text, TextInput, Textarea } from '@mantine/core'
import { useState } from 'react'
import { useSimulateReply, type ClaimDetail, type Repairer } from './api'

/** Stands in for the repairer's system replying, optionally with a revised estimate (ADR 0007). */
export function ReplyDialog({ claim, repairer, onClose }: { claim: ClaimDetail; repairer: Repairer; onClose: () => void }) {
  const reply = useSimulateReply(claim.id, repairer.id)
  const [body, setBody] = useState('')
  const [estimate, setEstimate] = useState('')

  return (
    <Modal opened onClose={onClose} title={`Simulate a reply from ${repairer.name}`}>
      <Stack>
        <Text size="xs" c="dimmed">
          For the demo. This calls the integration endpoint that {repairer.name}&apos;s own system would call.
        </Text>
        <Textarea label="Reply" value={body} onChange={(event) => setBody(event.currentTarget.value)} autosize minRows={2} />
        <TextInput
          label={`Revised estimate in ${claim.currency} (optional)`}
          placeholder="95000"
          value={estimate}
          onChange={(event) => setEstimate(event.currentTarget.value)}
        />
        {reply.isError && (
          <Alert color="red" variant="light">
            {reply.error.message}
          </Alert>
        )}
        <Group justify="flex-end">
          <Button variant="default" onClick={onClose}>
            Cancel
          </Button>
          <Button
            disabled={body.trim() === ''}
            loading={reply.isPending}
            onClick={() =>
              reply.mutate(
                {
                  claimNumber: claim.number,
                  body: body.trim(),
                  revisedEstimate: estimate.trim() ? { amount: estimate.trim(), currency: claim.currency } : null,
                },
                { onSuccess: onClose },
              )
            }
          >
            Send reply
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}
