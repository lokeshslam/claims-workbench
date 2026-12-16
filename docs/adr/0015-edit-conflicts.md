# 0015. Detect conflicting edits with a version check

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

Two adjusters, or one adjuster in two tabs, can work on the same claim. Without a check, the second save silently overwrites the first. The brief asks how the system handles stale data.

## Decision

- **Version column:** `claim.version` is a JPA `@Version` column.
- **What increases it:** stage changes, assessments and payments.
- **What sends it:** each of those requests carries the version the adjuster was looking at, in the request body.
- **On mismatch:** the server returns 409 `STALE_VERSION` with the current version, who changed the claim and when.
- **In the UI:** "This claim was changed by … at …. Reload?" The adjuster's form input is kept.

The same check stops a double-clicked Approve or assessment from being applied twice: the second request is stale.

## Alternatives considered

- **`If-Match` header with an ETag.** The more HTTP-standard way. A field in the body is simpler for the frontend to send and test. Switching later changes only the controllers and the API client.
- **Pessimistic locking (lock the claim while it's open).** Locks get left behind when tabs close, and adjusters get blocked by colleagues who walked away.
- **Last write wins.** Silent data loss on financial decisions.

## Consequences

- Messages and documents don't use the claim version, so they never conflict with claim edits. Message sends are protected by `Idempotency-Key` instead.
