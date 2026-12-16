# Slice 9: README and Wrap-up — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A reviewer can clone the repository, run it by following the README, walk through the demo, and find the decisions, known gaps and next steps without reading the code. Done when a fresh clone runs by following the README (roadmap, slice 9).

**Architecture:** documentation only, plus one verification run.
- **README:** stays the entry point, and detail stays in design.md, the ADRs and JOURNAL.md.
- **Clean-clone run:** follows the README literally on a copy of the committed repository, and runs the demo walkthrough against fresh sample data, so every number the README quotes is checked.

**Checked before writing this plan:**
- **The README's Node requirement is wrong.** It says "Node.js 20 or later", but Vite 8 and its React plugin need **20.19+ or 22.12+**. React Router 7.18 and Vitest 4 accept that range.
- **Demo claim facts, from the seed file** (not the local database, which has demo changes in it). MC-2026-0012:
  - claimant Rohan Iyer, adjuster Ananya Rao, repairer Sharma Auto Works
  - reserve ₹70,000, nothing paid
  - policy limit ₹5,00,000, excess ₹5,000
  - estimates ₹62,000 then ₹85,000
- **Other claims the walkthrough uses:** MC-2026-0013 belongs to Vikram Mehta. MC-2026-0014's repairer is Speedline Motors (always fails), with a seeded Failed message.
- **Docker project names:** `compose.yaml` has no `name:` key, so Compose names the project after its folder. A clone in a folder also called `claims-workbench` would take over the running database container and volume. The clone therefore goes into a differently named folder.

## Global constraints

- **No code changes** unless the clean-clone run finds a problem; any fix is reported before it is committed.
- **The journal's blanks are the user's:** the "Why (my reasoning)" lines, browser checks, time per slice and the Reflection. The AI never fills them in.
- **Each task adds its journal entry before asking to commit.**

## Decisions made in this plan (confirm or change before Task 1)

1. **The walkthrough follows the brief's own flow** on MC-2026-0012: caseload → review incident and coverage → repair estimates → assessment → stage change → message the repairer. Extras follow: edit conflicts, a failing repairer, documents, and caseload filters.
2. **No new ADRs.** The decisions made while building are listed in a short README section, linking to where design.md and the journal already record them:
   - the caseload's read-only cross-module query
   - the suggested payment only while a claim is Approved
   - Postgres settling repeated sends
   - at-least-once delivery
   - file type from contents
3. **Two known gaps found while building are added to design.md section 8:**
   - **No warning when the reserve exceeds what the policy can pay** (seen on MC-2026-0010; your decision in entry 52 was not to add one).
   - **The end-to-end tests row now names what is checked by hand today:** the background sender's schedule, a browser's real file upload, and the demo flow itself.
4. **Next steps, in this order:**
   1. Sign-in and claim-level access control.
   2. End-to-end browser tests of the demo flow.
   3. Authority limits.
   4. Repairer integration for real (partner API, signed callbacks, delivery receipts, alerts on Failed).
   5. Document storage for real (object storage, virus scanning, retention).
   6. Property claim screens.
   7. Currency reporting.
5. **The journal's Reflection gets an AI-compiled fact index:** under each prompt, the entry numbers that hold the evidence (for example, where AI was wrong and what caught it). It's clearly labelled as compiled by the AI. The reflection text itself stays yours.
6. **The clean-clone run** clones the committed repository into `workbench-clean-clone`, a different folder name, so Docker treats it as a separate project. It uses database port 5441, the README's own other-port instructions.
   - **Your servers:** the running servers are stopped during the run (the clone needs ports 8080 and 5173) and restarted afterwards.
   - **What it proves:** the repository is complete. It can't prove a machine with nothing cached, since Maven and npm downloads are shared on this machine.
7. **The README quotes the final test counts** (backend 147, frontend 59), labelled as at the end of the build.

**Estimate:** 30 min.

---

### Task 1: README, design.md and journal wrap-up

**Files:**
- Modify: `README.md`
- Modify: `docs/design.md` (section 5 documents note, section 8 gaps, section 9 outcome)
- Modify: `JOURNAL.md` (Reflection fact index; this task's entry)

- [ ] **Step 1: Check design.md's API table against the contract**

Every endpoint in design.md section 5 should exist in `contract/openapi.json`, and the other way round:

```bash
S=<scratchpad>
jq -r '.paths | to_entries[] | .key as $p | .value | keys[] | "\(ascii_upcase) \($p)"' contract/openapi.json \
  | sed 's#/api/v1##; s#{[a-zA-Z]*}#{id}#g' | sort > "$S/contract-endpoints.txt"
grep -oE '`(GET|POST|PUT|DELETE) /[^` ?]*' docs/design.md | tr -d '`' | sed 's#{[a-zA-Z]*}#{id}#g' | sort -u > "$S/design-endpoints.txt"
diff "$S/design-endpoints.txt" "$S/contract-endpoints.txt"
```

Expected: no differences. If there are any, fix design.md to match the code (the code is the source of truth after nine slices), and record each fix in this task's journal entry.

- [ ] **Step 2: design.md**

**Section 5, Documents table:** add a row after `DELETE /documents/{id}`:

```markdown
| (all uploads) | The type is recognised from the file's first bytes, not its name; files are stored under generated names, so an uploaded name never becomes part of a path |
```

**Section 8, Known gaps:**
- Replace the "End-to-end tests" row with:

  ```markdown
  | End-to-end tests | Time | Browser tests of the demo flow. Checked by hand today: the background sender's 2-second schedule, a browser's real file upload, and the flow itself |
  ```

- Add a row before "Currency conversion":

  ```markdown
  | Reserve above what the policy can pay | Seen on MC-2026-0010 (reserve at the full limit, ignoring the excess); left as is (JOURNAL.md entry 52) | A warning when the reserve exceeds the limit less excess and payments |
  ```

**Section 9, Build order:** after the "**Estimate:**" paragraph, add:

```markdown
**Outcome:** all nine slices were built and nothing was cut. Estimates were revised slice by slice in each plan ([roadmap](plans/2026-12-16-roadmap.md)); the actual time per slice is in [JOURNAL.md](../JOURNAL.md).
```

- [ ] **Step 3: README**

Replace `README.md` with the text below. The walkthrough's numbers for steps 4–5 (the assessment, the suggested payment) are checked against fresh data in Task 2 and corrected there if needed.

````markdown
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
| Caseload and workload | Basic | My claims or everyone's, filtered by stage, type and search, sorted by age, outstanding, potential or incident date. Counts per stage and totals per currency |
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

1. **Caseload.** Ananya's active claims, longest-waiting first, under the workload strip. Open **MC-2026-0012** (Rohan Iyer).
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
- **Caseload:** switch to All, filter by stage, search for "iyer", and sort by Outstanding. The URL keeps the view, so Back and bookmarks work.

## Tests

```bash
cd backend && ./mvnw verify   # needs Docker: integration tests start their own Postgres
cd frontend && npm test
```

At the end of the build:
- **Backend:** 147 tests. Unit tests cover the rules: coverage warnings, exposure, the stage lifecycle, money, the suggested payment and the retry schedule. Integration tests run the API against a real Postgres.
- **Frontend:** 59 tests of components and pages, with the API faked by MSW.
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
````

- [ ] **Step 4: The Reflection's fact index**

Under each of the four Reflection prompts in `JOURNAL.md`, add one line that starts with `_Compiled by the AI from the entries above:_`, followed by the relevant entry numbers, each with a few words:
- **Where AI saved the most time:** entries where whole plans or tasks came out right first time. Examples: 48, 49, 54, 56 and 60 had every new test passing on the first run.
- **Where AI was wrong, and how it was caught:** every entry recording an AI mistake, each with what caught it (a test, lint, a contract check, reading the code, or you). Search the journal for "corrected", "wrong", "deviation" and "caught".
- **Where I overrode AI:** every "I decided" line that differs from what the AI proposed.
- **What I would do differently:** no index. That one is yours alone.

Leave every `_…_` blank in place: they are yours.

- [ ] **Step 5: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add README.md docs/design.md JOURNAL.md
git commit -m "Wrap up the README: walkthrough, decisions, known gaps and next steps"
```

---

### Task 2: Clean-clone run-through

**Files:**
- Modify (only if the run finds something): `README.md`, and whatever the problem is in
- Modify: `JOURNAL.md` (this task's entry, and the list of blanks left for you)

- [ ] **Step 1: Free the ports and clone the committed state**

Stop the backend and frontend that are running from the main repository; the clone needs ports 8080 and 5173. Then:

```bash
C=<scratchpad>/workbench-clean-clone      # a different folder name: Docker treats it as a separate project
rm -rf "$C" && git clone /Users/lokeswarayadav.m/Documents/TryIt/claims-workbench "$C"
cd "$C" && docker compose ls                    # confirm the main project is untouched before going on
```

- [ ] **Step 2: Follow the README exactly**

Follow "Run locally" in the clone, using the README's other-port instructions with `DB_PORT=5441`:
- **Database:** `DB_PORT=5441 docker compose up -d --wait`
- **Backend:** `cd backend && ./mvnw verify`, then `DB_PORT=5441 ./mvnw spring-boot:run` in the background.
- **Frontend:** `cd frontend && npm install && npm test && npm run build`, then `npm run dev` in the background.

Expected:
- `docker compose ls` shows `workbench-clean-clone` as its own project.
- The backend passes 147 tests and the frontend 59, and the build succeeds.
- `http://localhost:5173` serves the app, and `/api/v1/adjusters` through it returns the 3 adjusters.

- [ ] **Step 3: Run the walkthrough against fresh data**

Through `http://localhost:5173/api/v1` as adjuster 1, take each walkthrough step with API calls and compare every number the README quotes:
1. **Caseload:** MC-2026-0012 appears.
2. **Warnings:** ₹15,000 and ₹5,000.
3. **Exposure:** ₹70,000 outstanding and ₹4,95,000 potential.
4. **Estimates:** ₹62,000 and ₹85,000. Approve is blocked, with its reason.
5. **Assessment:** Accept, ₹85,000 approved, reserve ₹80,000. Approve is then allowed. Approve, and check that the suggested payment is ₹80,000.
6. **Messaging:** send a message, which is Delivered within a few seconds, then simulate a reply.

Also check each extra:
- **Edit conflicts:** a stale-version stage change on MC-2026-0013 returns 409, naming who changed it.
- **A failing repairer:** retrying MC-2026-0014's message ends Failed after about 40 s.
- **A revised estimate before a decision:** a reply with a higher estimate on an Under review claim raises the warning.
- **Documents:** an upload, download and delete round trip.
- **Caseload:** the `q=iyer` search finds MC-2026-0012.

If a number or behaviour differs from the README, correct the README to what the app does, or report it if it looks like a bug. Don't fix code without asking.

- [ ] **Step 4: Tear down and restore**

Stop the clone's servers, then:
1. Run `DB_PORT=5441 docker compose down -v` in the clone. It removes only the clone's container and volume; check with `docker compose ls`.
2. Delete the clone folder.
3. Restart the backend and frontend from the main repository, so your browser checks can continue.

- [ ] **Step 5: Journal entry, the blanks list, commit**

Add the task's journal entry:
- what the run found, and anything corrected
- the clean-clone limitation (Maven and npm caches are shared)

Then, in the chat (not in the journal), list every `_…_` blank left for you, by entry number.

```bash
git add README.md JOURNAL.md
git commit -m "Check the README from a clean clone"
```
