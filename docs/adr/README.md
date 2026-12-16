# Architecture decision records

Each record states the context, the decision, the alternatives considered and the consequences.

| # | Decision |
|---|---|
| [0001](0001-scope-and-depth.md) | One end-to-end motor workflow, with depth set per part |
| [0002](0002-coverage-warnings.md) | Coverage check shows warnings; the adjuster decides |
| [0003](0003-liability-exposure.md) | Liability exposure: outstanding, potential, and an estimate-gap warning |
| [0004](0004-currency.md) | INR as main currency, totals grouped per currency, Indian digit grouping |
| [0005](0005-claim-lifecycle.md) | Claim lifecycle with server-enforced stage rules |
| [0006](0006-structured-assessments.md) | Structured, append-only assessments; no authority limits |
| [0007](0007-repairer-messaging.md) | Repairer messages are sent in the background; replies come in through an endpoint |
| [0008](0008-adjuster-picker.md) | An adjuster picker instead of real sign-in |
| [0009](0009-one-service-with-modules.md) | One backend service, split into modules |
| [0010](0010-spring-boot.md) | Backend in Java with Spring Boot |
| [0011](0011-postgresql.md) | PostgreSQL, run locally in Docker |
| [0012](0012-react-tanstack-query.md) | React single-page app with TanStack Query for server data |
| [0013](0013-api-contract.md) | Code-first API contract, committed to the repository |
| [0014](0014-mantine.md) | Mantine for UI components |
| [0015](0015-edit-conflicts.md) | Detect conflicting edits with a version check |
