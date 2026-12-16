# 0003. Liability exposure: outstanding, potential, and an estimate-gap warning

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

Adjusters and the business need to know how much money claims still represent. "Outstanding" has a standard industry meaning. "Potential" does not, so it has to be defined.

## Decision

- **Outstanding = reserve − paid.**
- **Potential = max(0, policy limit − excess − paid).** The worst case under the policy.
- **Estimate gap:** when the latest repair estimate is above the reserve, a warning shows the difference. It is a warning, not a third figure.
- **Declined and Closed claims:** moving a claim to Declined or Closed releases its remaining reserve, so outstanding and potential become zero.

## Alternatives considered

- **Potential = the gap to the latest estimate.** Useful ("is my reserve too low?"), but it only exists once an estimate arrives. Kept as a warning instead.
- **Both as figures.** A third number per claim adds noise to the caseload without helping the adjuster act.

## Consequences

- Every claim has two figures from day one, and the caseload can sort by either.
- The estimate gap appears where the adjuster acts on it, next to the reserve, at assessment time.
- Potential ignores the liability share (Partial). It is a deliberate upper bound.
