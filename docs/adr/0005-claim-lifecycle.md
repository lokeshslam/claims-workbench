# 0005. Claim lifecycle with server-enforced stage rules

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

"Update claim status and record decisions" needs a defined set of stages and rules for moving between them. Without rules, a claim could be approved with no assessment or reopened with no explanation.

## Decision

The stages are:

- Open
- Under review
- Awaiting info
- Approved
- Declined
- Settled
- Closed (can be reopened)

Rules:

- **Approved** requires a current assessment with liability Accept or Partial, and a reserve above zero.
- **Declined** and **reopen** require a reason.
- **Settled** requires a payment above zero and no more than outstanding.

The server enforces every rule. The claim response lists each possible next stage with `allowed` and `blockedReason`, so the UI never duplicates the rules.

## Alternatives considered

- **Open / In progress / Closed.** Less to build, but there's nothing to enforce and no lifecycle to demonstrate.
- **Add fraud referral, recovery from the other party's insurer, and legal disputes.** Realistic, but it costs time without strengthening the demo.

## Consequences

- One rule set, in one place, tested exhaustively at unit level.
- The UI can explain why an action is unavailable rather than just hiding it.
- Every move is recorded in `status_history`.
