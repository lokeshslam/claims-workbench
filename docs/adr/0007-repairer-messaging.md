# 0007. Repairer messages are sent in the background; replies come in through an endpoint

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

Adjusters communicate with partner repairers. There is no real repairer system. A real one would be slow at times and unavailable at others, and the adjuster should neither wait for it nor lose a message because of it. The brief asks which operations can be asynchronous and how the system handles failure.

## Decision

- **Sending:** the message is saved straight away with status Sending, and the request returns 202.
- **Delivery:** a scheduled job delivers it through a `RepairerGateway` interface, retrying with growing gaps. It becomes Delivered, or Failed after 5 attempts. A Failed message can be retried by hand.
- **The message row is the queue.** Saving it and queueing it is one insert, so there are no partial writes.
- **Duplicates:** an `Idempotency-Key` header stops a double-click or network retry from sending twice.
- **Replies:** they arrive at `POST /integrations/repairers/{repairerId}/messages`, the way a partner system would call. They can include a revised estimate. The UI has a "Simulate repairer reply" button for the demo.
- **Fake gateway:** `FakeRepairerGateway` adds a delay and always fails for one configured repairer, so failure can be demonstrated.

## Alternatives considered

- **Log only, nothing sent.** It would really be a notes field; it shows nothing about asynchronous work or failure.
- **A separate repairer screen.** More convincing, but roughly doubles the UI work.
- **A separate outbox table.** Unnecessary here, because the message itself is what gets delivered.

## Consequences

- The UI re-checks messages every 3 s while any is Sending.
- `FOR UPDATE SKIP LOCKED` means more than one app instance can run the sender safely.
- The inbound endpoint has no caller authentication (known gap: signed callbacks).
