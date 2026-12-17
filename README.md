# ProtectYou Claims Workbench

A workbench for claims adjusters: manage a caseload, review a motor claim, check coverage and repair estimates, record an assessment, move the claim through its stages, attach documents and message the partner repairer, with liability exposure visible throughout.

- **Backend:** Java 25, Spring Boot 4.2, Spring Data JPA, Flyway
- **Database:** PostgreSQL 18 (Docker Compose locally, Testcontainers in tests)
- **Frontend:** React 19, TypeScript, Vite, Mantine, TanStack Query

## What it does

| Area | Depth | What's there |
|---|---|---|
| Claim review and decision | Full | Incident, policy, coverage warnings, repair estimates and exposure on one page. Stage changes follow server-enforced rules, and a blocked stage says why. Structured assessments set the reserve. Settlement suggests the payment. Conflicting edits are detected and explained |
| Repairer messaging | Full | Messages are delivered in the background with retries, and a Failed message can be retried. Repairer replies, optionally with a revised estimate, arrive through an integration endpoint; a "Simulate repairer reply" button stands in for the repairer's system |
| Caseload and workload | Basic | My claims or everyone's, filtered by stage, type and search, sorted by age, outstanding, potential or incident date. A clickable tile per stage with its count, and money tiles per currency |
| Documents | Basic | Upload (PDF, JPEG or PNG, up to 10 MB), list, download and delete, stored on local disk |

Motor claims only: property claims exist in the data but have no screens of their own ([ADR 0001](docs/adr/0001-scope-and-depth.md)).

## Run locally

Prerequisites: JDK 25, Node.js 20.19+ or 22.12+, Docker.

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

`./mvnw spring-boot:run` uses the `local` profile, which loads sample data: 3 adjusters, 6 repairers and 25 claims across six markets. To reset the data, run `docker compose down -v` and start again. Uploaded documents are stored in `backend/data/documents/` (git-ignored).

If port 5434 is taken, choose another and pass it to both steps:

```bash
DB_PORT=5440 docker compose up -d --wait
DB_PORT=5440 ./mvnw spring-boot:run
```

## Demo walkthrough

Choose **Ananya Rao** in "Working as" (top right). On fresh sample data:

1. **Caseload.** Ananya's active claims, longest-waiting first, under the stage and money tiles. Open **MC-2026-0012** (Rohan Iyer).
2. **Incident and coverage.** Rear-ended by a bus; a comprehensive policy with a ₹5,00,000 limit and ₹5,000 excess. The warnings show "Latest estimate exceeds the reserve by ₹15,000" and "Excess applies: ₹5,000". Exposure is ₹70,000 outstanding and ₹4,95,000 potential.
3. **Repair estimates.** Two from Sharma Auto Works, ₹62,000 and then ₹85,000. **Approve** is disabled until an assessment accepts liability, and says so.
4. **Assessment.** Record one: Accept, approved repair cost ₹85,000, new reserve ₹80,000 with a reason, and acknowledge the estimate warning. The reserve and exposure update.
5. **Stage change.** Approve. (Optionally, Settle: the suggested payment is ₹80,000, the approved cost less the excess; then Close.)
6. **Repairer.** Send Sharma Auto Works a message: it shows Sending, then Delivered within a few seconds. Use **Simulate repairer reply** to answer as the repairer; a revised estimate in the reply appears in the estimates.

Also worth trying:
- **Edit conflicts:** open MC-2026-0013 in two tabs and change its stage in one. The other tab's next change is refused, saying who changed the claim and when, and offers to reload.
- **A failing repairer:** MC-2026-0014's message to Speedline Motors has failed. Retry it and watch the attempts climb until it fails again, after about 40 seconds.
- **A revised estimate before a decision:** on an Under review claim, a simulated reply with a higher estimate raises the "exceeds the reserve" warning at once.
- **Documents:** attach a PDF to a claim, download it again, and delete it.
- **Caseload:** use the side menu's views (All claims, Awaiting info, Ready to settle), click a stage tile to filter to that stage and again to clear it, search for "iyer", and sort by Outstanding. The URL keeps the view, so Back and bookmarks work.

## Tests

```bash
cd backend && ./mvnw verify   # needs Docker: integration tests start their own Postgres
cd frontend && npm test
```

At the end of the build:
- **Backend:** 147 tests. Unit tests cover the rules: coverage warnings, exposure, the stage lifecycle, money, the suggested payment and the retry schedule. Integration tests run the API against a real Postgres.
- **Frontend:** 63 tests of components and pages, with the API faked by MSW.
- **Checked by hand, not by automated tests:** the background sender's 2-second schedule, a browser's real file upload, and the whole demo flow in a browser (see [known gaps](#known-gaps-and-next-steps)).

## API contract

The backend generates its OpenAPI contract, and a copy is committed at [contract/openapi.json](contract/openapi.json). A backend test fails whenever the API and the committed file differ, so contract changes are always visible in review. The frontend's TypeScript types are generated from that file into `frontend/src/api/schema.ts`, which is also committed:

```bash
cd backend && ./mvnw test -Dtest=OpenApiContractTest -Dcontract.update=true   # after an intended API change
cd frontend && npm run gen:api
```

`npm run gen:api` runs a pinned `openapi-typescript` through `npx`, because that tool needs TypeScript 5 and the app uses TypeScript 7. It downloads the tool the first time it runs. Building the app never needs it.

With the backend running, Swagger UI is at http://localhost:8080/swagger-ui.html.

## Design decisions

Each decision record states the alternatives that were considered ([index](docs/adr/README.md)):

- **Scope:** one end-to-end motor workflow at full depth; caseload and documents at basic depth ([0001](docs/adr/0001-scope-and-depth.md)).
- **Coverage:** the system warns and the adjuster decides ([0002](docs/adr/0002-coverage-warnings.md)).
- **Exposure:** outstanding and potential (the worst case), never below zero ([0003](docs/adr/0003-liability-exposure.md)).
- **Currency:** INR first, totals per currency and never mixed, Indian digit grouping ([0004](docs/adr/0004-currency.md)).
- **Stages:** the rules are enforced by the server, and the UI shows why a stage is blocked ([0005](docs/adr/0005-claim-lifecycle.md)).
- **Assessments:** structured and append-only ([0006](docs/adr/0006-structured-assessments.md)).
- **Messaging:** sent in the background; replies come in through an endpoint ([0007](docs/adr/0007-repairer-messaging.md)).
- **Sign-in:** an adjuster picker stands in for it ([0008](docs/adr/0008-adjuster-picker.md)).
- **Stack:** one Spring Boot service split into modules ([0009](docs/adr/0009-one-service-with-modules.md), [0010](docs/adr/0010-spring-boot.md)), PostgreSQL ([0011](docs/adr/0011-postgresql.md)), React with TanStack Query ([0012](docs/adr/0012-react-tanstack-query.md)), Mantine ([0014](docs/adr/0014-mantine.md)).
- **Contract:** code-first and committed ([0013](docs/adr/0013-api-contract.md)).
- **Edit conflicts:** a version check ([0015](docs/adr/0015-edit-conflicts.md)).

Decided while building (recorded in [design.md](docs/design.md) and [JOURNAL.md](JOURNAL.md)):
- **Caseload query:** the caseload and workload read across module tables with one read-only query, so they can sort and total by exposure. A test checks its money figures against the claim page on every sample claim.
- **Suggested payment:** shown only while a claim is Approved, the only time a payment can be made.
- **Repeated message sends:** settled by Postgres (`insert … on conflict do nothing`), so even simultaneous repeats create one message.
- **Delivery:** one message per transaction, at least once. A delivery that timed out may arrive twice, and carries its id so the repairer can tell.
- **Uploads:** recognised by their contents, not their names, and stored under generated names.

## Known gaps and next steps

The full table, with what production would need, is in [design.md section 8](docs/design.md#8-known-gaps). In short:
- **Sign-in and access control:** no real sign-in, and any adjuster can act on any claim.
- **Authority limits:** none on reserves or payments.
- **Repairer integration:** only a simulated one. Delivery is at least once.
- **Documents:** local disk only, with no virus scanning and no de-duplication.
- **End-to-end tests:** none in a browser.
- **Reserve warning:** none when a reserve is above what the policy can pay.

Next steps, in order:
1. **Sign-in and access control:** real sign-in (OIDC) and claim-level access, replacing the picker.
2. **End-to-end tests:** browser tests of the demo flow, covering what is checked by hand today.
3. **Authority limits:** for reserves and payments, with supervisor approval.
4. **Repairer integration:** the partner's real API, signed inbound callbacks, delivery receipts, and an alert when a message fails.
5. **Document storage:** object storage, virus scanning and retention rules.
6. **Property claims:** their own screens.
7. **Currency reporting:** reporting in a base currency.

## Repository layout

```
backend/      Spring Boot API (uploaded documents go in backend/data/, git-ignored)
frontend/     React single-page app
contract/     OpenAPI contract generated by the backend (committed)
docs/         Design, decision records (adr/) and build plans (plans/)
compose.yaml  Local Postgres
JOURNAL.md    AI Working Journal
```

## AI Working Journal

[JOURNAL.md](JOURNAL.md) records, entry by entry, what was asked, what the AI proposed and did, what was decided and why, and where the AI was wrong and how that was caught. It ends with a reflection on AI's effect on pace and quality.

**Time spent:** about 4 h 20 min on design (45 min) and build (3 h 35 min). The journal was finished afterwards.
