import { Alert, Badge, Button, Group, Loader, Stack, Text, Textarea } from '@mantine/core'
import { useState } from 'react'
import { formatDateTime } from '../../shared/format'
import { Panel } from '../../shared/Panel'
import { useMessages, useRetryMessage, useSendMessage, type ClaimDetail, type Message } from './api'
import { ReplyDialog } from './ReplyDialog'

const statusBadge: Record<Message['status'], { label: string; color: string }> = {
  SENDING: { label: 'Sending', color: 'blue' },
  DELIVERED: { label: 'Delivered', color: 'green' },
  FAILED: { label: 'Failed', color: 'red' },
  RECEIVED: { label: 'Received', color: 'gray' },
}

/**
 * The thread with the claim's repairer. Sending only queues the message; delivery happens in the background
 * (ADR 0007), and the thread re-checks every 3 s while anything is still Sending.
 */
export function MessagesPanel({ claim }: { claim: ClaimDetail }) {
  const messages = useMessages(claim.id, claim.repairer !== null)
  const send = useSendMessage(claim.id)
  const retry = useRetryMessage(claim.id)
  const [draft, setDraft] = useState('')
  // One key per draft: sending the same text again reuses it, so a lost response can't create a duplicate.
  const [draftKey, setDraftKey] = useState(() => crypto.randomUUID())
  const [replying, setReplying] = useState(false)
  // A local constant, so the null check below also holds inside callbacks.
  const repairer = claim.repairer

  if (repairer === null) {
    return (
      <Panel title="Repairer messages">
        <Text size="sm" c="dimmed">
          No repairer is assigned to this claim, so there is no one to message.
        </Text>
      </Panel>
    )
  }

  const startNewDraft = (text: string) => {
    setDraft(text)
    setDraftKey(crypto.randomUUID())
  }

  return (
    <Panel title="Repairer messages">
      <Stack>
        {messages.isPending && <Loader size="sm" aria-label="Loading messages" />}
        {messages.isError && (
          <Alert color="red" variant="light" title="Couldn't load messages">
            <Button size="xs" variant="light" onClick={() => void messages.refetch()}>
              Retry
            </Button>
          </Alert>
        )}
        {messages.isSuccess && messages.data.length === 0 && (
          <Text size="sm" c="dimmed">
            No messages yet
          </Text>
        )}
        {messages.data?.map((message) => (
          <Stack key={message.id} gap={2}>
            <Group justify="space-between">
              <Text size="xs" c="dimmed">
                {message.direction === 'OUTBOUND'
                  ? `${message.sentBy?.name ?? 'Adjuster'} to ${message.repairer.name}`
                  : `From ${message.repairer.name}`}{' '}
                · {formatDateTime(message.createdAt)}
              </Text>
              <Badge size="sm" variant="light" color={statusBadge[message.status].color}>
                {statusBadge[message.status].label}
              </Badge>
            </Group>
            <Text size="sm">{message.body}</Text>
            {message.status === 'SENDING' && message.attempts > 0 && (
              <Text size="xs" c="dimmed">
                Trying again: {message.lastError}
              </Text>
            )}
            {message.status === 'FAILED' && (
              <Group gap="xs">
                <Text size="xs" c="red">
                  Not delivered after {message.attempts} attempts: {message.lastError}
                </Text>
                <Button
                  size="compact-xs"
                  variant="light"
                  loading={retry.isPending && retry.variables === message.id}
                  onClick={() => retry.mutate(message.id)}
                >
                  Retry
                </Button>
              </Group>
            )}
          </Stack>
        ))}

        <Textarea
          label={`Message to ${repairer.name}`}
          value={draft}
          onChange={(event) => startNewDraft(event.currentTarget.value)}
          autosize
          minRows={2}
        />
        {send.isError && (
          <Alert color="red" variant="light">
            {send.error.message}. Your message is kept: send it again.
          </Alert>
        )}
        <Group justify="space-between">
          <Button size="xs" variant="subtle" onClick={() => setReplying(true)}>
            Simulate repairer reply
          </Button>
          <Button
            size="xs"
            disabled={draft.trim() === ''}
            loading={send.isPending}
            onClick={() =>
              send.mutate(
                { body: draft.trim(), idempotencyKey: draftKey },
                { onSuccess: () => startNewDraft('') },
              )
            }
          >
            Send
          </Button>
        </Group>
        {replying && <ReplyDialog claim={claim} repairer={repairer} onClose={() => setReplying(false)} />}
      </Stack>
    </Panel>
  )
}
