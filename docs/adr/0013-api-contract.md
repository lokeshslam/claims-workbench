# 0013. Code-first API contract, committed to the repository

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

The brief asks what the contract between frontend and backend is, and who defines it. The frontend's types must come from the contract, not be copied by hand.

## Decision

- **Source of the contract:** springdoc-openapi generates the OpenAPI spec from the Spring controllers.
- **Committed copy:** a copy is committed at `contract/openapi.json`.
- **Drift test:** a backend test compares the running app's spec with the committed copy and fails when they differ. Running the test with `-Dcontract.update=true` rewrites the file, so every contract change shows up in review as a file change.
- **Frontend types:** the frontend generates them from the committed file with `openapi-typescript` (`npm run gen:api`).
- **Ownership:** the backend owns and publishes the contract. The endpoints are shaped by what the adjuster's screens need.

## Alternatives considered

- **Contract first** (write the OpenAPI spec by hand, generate server code). The strongest story when separate teams build each side. But Java code generators often lag new Spring Boot versions, and Spring Boot 4.2 is very new, so tooling problems could eat the time.
- **No formal contract** (TypeScript types written to mirror the Java classes). Fastest, but the two sides drift apart.

## Consequences

- Nobody can change the contract by accident; the failing test forces a visible update.
- If springdoc lags Spring Boot 4.2, the fallback is a hand-maintained spec file checked by the same test.
