# 0009. One backend service, split into modules

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

The brief asks whether the backend is one service or several. Approving a claim touches the claim, the assessment, the reserve and the history together, and all of it must succeed or fail as one.

## Decision

One Spring Boot service with five modules: claims, policies, assessments, documents and messaging, plus shared code. Each module owns its tables. Other modules call its public service class, never its repositories.

## Alternatives considered

- **Several services.** Cross-module steps would become distributed transactions, with network calls and consistency problems, and more to run locally, for no benefit at this size.
- **One service with no internal structure.** Fastest to start, but there would be nothing to point to as a boundary or a future split.

## Consequences

- One database transaction covers each workflow step.
- The module boundaries show where to split later. Messaging and documents are the likely first candidates, since they already work in the background.
- Nothing stops a developer from breaking a boundary except review. A module-boundary test (for example, Spring Modulith or ArchUnit) would enforce it.
