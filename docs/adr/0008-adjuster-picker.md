# 0008. An adjuster picker instead of real sign-in

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

"View their assigned claims" needs the system to know who the adjuster is. Showing conflicting edits also needs at least two adjusters. Real sign-in would take a large share of the time budget.

## Decision

A "Working as" picker over three sample adjusters. The frontend keeps the choice in `localStorage` and sends it as `X-Adjuster-Id` on every request. A missing or unknown id gets 401.

## Alternatives considered

- **One built-in adjuster.** "My claims" means nothing, and conflicting edits can't be shown.
- **Spring Security with tokens and a local identity server.** Correct for production, but costly here and it adds nothing to the demo.

## Consequences

- Two browser tabs as two adjusters show the edit-conflict handling live.
- Any adjuster can act on any claim. Real sign-in through the company identity provider, with access control, is the first production gap.
