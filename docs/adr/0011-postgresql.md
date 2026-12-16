# 0011. PostgreSQL, run locally in Docker

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

Claims data is structured and involves money. The design needs:

- exact decimal amounts
- transactions spanning several tables (approving a claim writes the status, assessment, reserve and history together)
- a version on each claim row, to detect conflicting edits
- totals grouped by currency across many claims

## Decision

PostgreSQL 18, run locally with Docker Compose on host port 5434 (changeable with `DB_PORT`):

- **Schema changes:** Flyway migrations are the only way the schema changes.
- **Hibernate:** runs with `ddl-auto=validate`. It checks the schema and never alters it.
- **Tests:** integration tests use Testcontainers with the same Postgres image.

Justification:

- **The data has a fixed, connected structure.** A policy has claims, and a claim has assessments, reserves, payments, messages and documents. Tables with foreign keys fit that shape, and the database rejects broken links the code might miss.
- **Money must be exact.** `numeric(14,2)` stores amounts exactly, never as floating point, alongside a currency code.
- **Each workflow step is all-or-nothing.** One transaction covers every table a step writes, so a failure leaves nothing half-done.
- **Conflicting edits are detected.** The claim's version column lets the app reject a save based on stale data.
- **Exposure totals are simple queries.** Per-currency totals are a single `GROUP BY` query.
- **Tests use the real database.** Testcontainers starts the same Postgres version as development, so test results reflect runtime behaviour.
- **Room to grow.** If motor and property claims later need very different details, `jsonb` columns can hold them without changing databases.

## Alternatives considered

- **H2 in memory.** No setup, but it behaves differently from production databases, so tests could pass on H2 and fail in production.
- **MongoDB.** Flexible for claim details that vary by line of business. But this data has a fixed structure, and multi-record transactions and totals across claims are harder there.
- **MySQL.** Would work. No advantage over Postgres here.
- **Oracle or SQL Server** (common at insurers). Either would work. The code uses standard JPA and SQL migrations, so switching is mostly a driver and dialect change. Postgres is free and runs anywhere in Docker, which suits the "must run locally" requirement.

## Consequences

- Running the app locally needs Docker.
- Every schema change is a versioned, reviewed migration file. That is a cost and also a benefit.
