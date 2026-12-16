# 0002. Coverage check shows warnings; the adjuster decides

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

The workflow includes "check policy coverage". The system could only display the policy, warn about problems, or decide coverage itself.

## Decision

Show the policy (cover type, period, status, limit, excess) and raise warnings for specific problems:

- policy not active
- incident outside the policy period
- loss type not covered by the cover type
- latest estimate above the policy limit
- latest estimate above the reserve
- an excess that applies

Warnings are worked out each time a claim is read. The adjuster must acknowledge each one in their assessment. The adjuster makes the coverage decision.

## Alternatives considered

- **Show only.** Simplest, but the adjuster has to spot every problem by eye, and there's no business logic to test.
- **Automatic decision.** Coverage decisions need human judgement and must be explainable. This would also need a rules engine, which doesn't fit the time.

## Consequences

- The rules are small, deterministic functions, which makes them good unit-test targets, including the date edge cases.
- Acknowledging a warning is recorded on the assessment, so the audit trail shows the adjuster saw it.
- Because warnings are never stored, they can't go out of date.
