# ProtectYou Claims Workbench

A workbench for claims adjusters: manage a caseload, review a claim, check coverage and repair estimates, record an assessment, move the claim through its stages, attach documents and message partner repairers, with liability exposure visible throughout.

- **Backend:** Java 25, Spring Boot 4.2, Spring Data JPA, Flyway
- **Database:** PostgreSQL 18 (Docker Compose locally, Testcontainers in tests)
- **Frontend:** React 19, TypeScript, Vite, Mantine, TanStack Query

## Run locally

Prerequisites: JDK 25, Node.js 20 or later, Docker.

```bash
# 1. Database (Postgres on host port 5434)
docker compose up -d --wait

# 2. Backend on http://localhost:8080
cd backend
./mvnw spring-boot:run

# 3. Frontend on http://localhost:5173 (second terminal)
cd frontend
npm install
npm run dev
```

Open http://localhost:5173.

`./mvnw spring-boot:run` uses the `local` profile, which loads sample data: 3 adjusters, 6 repairers and 25 claims across six markets. The demo claim is **MC-2026-0012** (adjuster Ananya Rao). To reset the data, run `docker compose down -v` and start again.

If port 5434 is taken, choose another and pass it to both steps:

```bash
DB_PORT=5440 docker compose up -d --wait
DB_PORT=5440 ./mvnw spring-boot:run
```

## Tests

```bash
cd backend && ./mvnw verify   # needs Docker: integration tests start their own Postgres
cd frontend && npm test
```

## Repository layout

```
backend/      Spring Boot API
frontend/     React single-page app
docs/         Design, decision records (adr/) and build plans (plans/)
compose.yaml  Local Postgres
JOURNAL.md    AI Working Journal
```

## Design

- [Design](docs/design.md): scope, domain rules, architecture, data model, API, failure handling, testing
- [Decision records](docs/adr/README.md): each decision with the alternatives considered
- [Known gaps](docs/design.md#8-known-gaps)

## AI Working Journal

[JOURNAL.md](JOURNAL.md)
