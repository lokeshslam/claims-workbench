# 0006. Structured, append-only assessments; no authority limits

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

"Records an assessment" is the adjuster's decision point. The system needs to use that decision: to allow approval, to update the reserve, and to calculate the payment.

## Decision

An assessment holds:

- liability (Accept, Partial with a percentage, or Decline)
- approved amount
- new reserve, with a reason when it changes
- the codes of the warnings the adjuster acknowledged
- notes

Assessments are never edited. Each new one becomes current and the earlier ones stay as history. The assessment and the claim's new reserve are saved in one transaction.

## Alternatives considered

- **Free-text note.** Quick, but the system can't check that an assessment exists or use its figures.
- **Authority limits (amounts above an adjuster's limit need supervisor sign-off).** This is how real insurers work, but it needs a second role and an approval queue. Recorded as a known gap.

## Consequences

- The full decision history is kept, which insurers need for audit and regulators.
- Approval and settlement read their inputs from the current assessment instead of trusting values sent by the client.
