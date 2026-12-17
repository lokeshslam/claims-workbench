# AI Working Journal

A running log of how I used AI on this project: what I asked, what it proposed, what I decided, and where I overrode or corrected it.

- **Tool:** Claude Code (Claude Opus 5.5)
- **Way of working:**
  - **Decisions:** Claude proposes 2–3 options with trade-offs and a recommendation, and I choose.
  - **Build tasks:** Claude implements test-first, adds a factual entry here, and stops. I review, add my reasoning, and tell Claude whether to commit.

## Entry template

```
### NN. Title (date, time spent)
- Asked:
- AI proposed:
- I decided:
- Why (my reasoning):
- Overrides / corrections:
```

---

## 2026-12-16: design, one decision at a time

### 01. Scope: what to build first
- **AI proposed:** four options, each a single workflow. It recommended caseload → claim → status change.
- **I decided:** none of those. I gave my own requirement list (8 capabilities) and an end-to-end motor example flow. Claude pointed out that 8 capabilities at equal depth wouldn't fit the time and proposed a depth split per part, which I accepted ([ADR 0001](docs/adr/0001-scope-and-depth.md)).
- **Why (my reasoning):** The brief values one coherent end-to-end workflow over many shallow features. So I listed the brief's capabilities myself, then kept the AI's depth split: the motor workflow in full, caseload and documents basic, so it fits the time.

### 02. What "check policy coverage" means
- **AI proposed:** show only / show plus warnings / automatic decision. It recommended warnings.
- **I decided:** show plus warnings; the adjuster decides ([ADR 0002](docs/adr/0002-coverage-warnings.md)).
- **Why (my reasoning):** I chose to show policy details with automatic warnings. Since this is an insurance claims process, I don't want the system making approval or rejection decisions automatically. Instead, it should highlight potential coverage issues, policy limits and excess amounts, giving the adjuster all the relevant information to make an informed decision. The goal is to help adjusters make better decisions, not replace their judgement.

### 03. Defining "potential" liability
- **AI proposed:** worst case under the policy / gap to the latest estimate / both. It recommended worst case as the figure and the estimate gap as a warning.
- **I decided:** as recommended ([ADR 0003](docs/adr/0003-liability-exposure.md)).
- **Why (my reasoning):** I chose worst-case liability as the potential amount because it gives us a clear view of the maximum financial exposure for a claim, based on the policy limit, excess and amount already paid. The gap between the reserve and the latest repair estimate can be shown separately as a warning to highlight if the current reserve might be insufficient.

### 04. Currency
- **AI proposed:** totals grouped per currency, never added together. Its examples used euros.
- **I decided:** the currency should be INR. When asked whether INR is the only currency or the main one: **INR as the main currency, others still exist**, with **Indian digit grouping** ([ADR 0004](docs/adr/0004-currency.md)).
- **Overrides / corrections:** changed the AI's default currency to INR and added Indian digit grouping.
- **Why (my reasoning):** The adjusters work in rupees, so INR is the main currency, and amounts use Indian grouping (₹1,20,000) the way they'd read them anywhere else. The other currencies stay for the overseas markets, but totals are never added across currencies.

### 05. Repairer communication
- **AI proposed:** log only / background sending with simulated replies / plus a separate repairer screen.
- **I decided:** background sending with simulated replies ([ADR 0007](docs/adr/0007-repairer-messaging.md)).
- **Why (my reasoning):** I chose background sending with simulated replies. In a real-world scenario, the repairer's system might be slow or temporarily unavailable, so I don't want the adjuster waiting for a response. Messages should be saved immediately and sent in the background, with clear delivery status and retry options if something fails. Simulated replies help demonstrate the complete communication flow. This gives us a realistic workflow while keeping the implementation simple and avoiding the need for an actual repairer system.

### 06. Claim lifecycle
- **AI proposed:** Open → Under review ⇄ Awaiting info → Approved or Declined → Settled → Closed, with reopen, plus rules for Approved, Declined and reopen.
- **I decided:** accepted as proposed ([ADR 0005](docs/adr/0005-claim-lifecycle.md)).
- **Why (my reasoning):** The lifecycle proposed is going to cover most of the scenarios in a claim system, so we chose it.

### 07. Assessments
- **AI proposed:** free-text note / structured assessment / structured plus authority limits.
- **I decided:** structured, **without** authority limits ([ADR 0006](docs/adr/0006-structured-assessments.md)).
- **Why (my reasoning):** A structured assessment gives the decision real fields (liability, approved amount, reserve) that the rules can check. Authority limits need a supervisor role and an approval queue, which the time didn't allow, so they're a known gap instead.

### 08. Who is the adjuster
- **AI proposed:** one built-in adjuster / adjuster picker / real sign-in.
- **I decided:** adjuster picker ([ADR 0008](docs/adr/0008-adjuster-picker.md)).
- **Why (my reasoning):** I chose the adjuster picker. Since this is a demo application, implementing a full authentication system would add unnecessary complexity. Instead, an adjuster picker with sample users lets us demonstrate individual caseloads and how different adjusters interact with the same claim. It also helps demonstrate concurrent editing and how the system handles conflicting updates. Real authentication can be integrated later using the company's existing login system when moving towards production.

### 09. One service or several
- **AI proposed:** one service split into modules / several services / one unstructured service.
- **I decided:** one service split into modules ([ADR 0009](docs/adr/0009-one-service-with-modules.md)).
- **Why (my reasoning):** I chose the modular monolith because it gives us a good balance between simplicity and maintainability. Since modules like Claims and Assessments (which also handles payments) are closely connected, keeping them in one application makes it easier to maintain data consistency and handle related operations within a single database transaction. At the same time, separating the application into well-defined modules avoids tightly coupled code and makes future changes easier. I don't want to introduce microservices and their additional complexity before there is a real need. If required, we can later extract modules like Documents or Messaging into independent services.

### 10. Backend
- **I decided:** Spring Boot over .NET ([ADR 0010](docs/adr/0010-spring-boot.md)).
- **Why (my reasoning):** I chose Java with Spring Boot, mainly because Java is my primary development language, so I can focus more on solving the business problem rather than spending time getting familiar with a new technology. Spring Boot offers rapid development, auto-configuration, dependency injection, easy database integration, built-in security support and a mature ecosystem for building scalable applications.

### 11. Database
- **I decided:** PostgreSQL in Docker, and I asked for the justification to be written down. Claude drafted it, plus answers to likely "why not X?" questions ([ADR 0011](docs/adr/0011-postgresql.md)).
- **Why (my reasoning):** The justification is in [ADR 0011](docs/adr/0011-postgresql.md).

### 12. Frontend
- **AI proposed:** React + TanStack Query / Angular / server-rendered pages.
- **I decided:** React + TanStack Query ([ADR 0012](docs/adr/0012-react-tanstack-query.md)).
- **Why (my reasoning):** I chose React with TypeScript because I'm already familiar with React, which helps me develop faster. React's component-based architecture promotes reusability, while TypeScript helps catch errors early and improves code maintainability.

### 13. API contract
- **AI proposed:** contract first / code first with a committed contract file / no formal contract. It recommended against contract first because Java code generators may lag Spring Boot 4.2.
- **I decided:** code first with a committed contract file ([ADR 0013](docs/adr/0013-api-contract.md)).
- **Why (my reasoning):** I chose code first with a committed API contract. Since we're using Spring Boot, we can generate the OpenAPI specification directly from the backend code and commit it to the repository. This keeps the API contract visible and version-controlled, while the frontend can generate TypeScript types from the same specification. This approach reduces manual effort, avoids frontend-backend mismatches and keeps the contract changes transparent during code reviews.

### 14. UI components
- **AI proposed:** plain CSS / Mantine / MUI.
- **I decided:** Mantine ([ADR 0014](docs/adr/0014-mantine.md)).
- **Why (my reasoning):** I chose Mantine because it provides ready-to-use components for tables, forms, dialogs, notifications and validation. This helps me build a clean, consistent and accessible UI without spending too much time on styling and basic components. It allows me to focus more on the actual business workflow rather than building UI components from scratch.

### 15. Design review
- **AI did:** presented the design in five sections (architecture, data model, API, screens, testing and build order). I approved each one.
- **Changes the AI made to its own design during review:**
  - **Section 2:** dropped the separate queue table it had proposed in section 1. The message row is enough.
  - **Section 4:** changed "allowed stages" from a plain list to `{to, allowed, blockedReason}`, so the UI can explain disabled buttons.
- **I checked:** that `Idempotency-Key` was in the design to stop duplicate messages. It was (section 3). Claude explained why stage changes and assessments don't need it: the version check already rejects a duplicate.
- **AI estimate:** 4–5 hours for the whole design, over the 2–3 hour target. Agreed to cut from the bottom of the build order if needed.
- **Rules the AI added while writing the spec, never discussed:**
  - The reserve is released when a claim is Declined or Closed.
  - A payment can't exceed outstanding.
  - Payable amount = approved × liability % − excess.
  - Only Warning-severity warnings need acknowledging.
  - Default caseload sort is longest-waiting first.
  - An unknown adjuster gets 401.
- **I decided:** after reviewing them, keep all six.
- **Time spent:** about 45 min. The commit times don't show it, because the whole design was committed in one go at 13:33.

---

## 2026-12-16: slice 1, project skeleton

### 16. Build plan and way of working
- **Asked:** for the build plan.
- **AI proposed:**
  - A roadmap of all 9 slices plus a detailed, full-code plan for slice 1 only. The planning method's default is full code for every slice up front, but that would go stale as soon as a slice changed my mind about the next one.
  - Plans saved in `docs/plans/`, not the method's default `docs/superpowers/plans/`.
- **I decided:**
  - Build step by step in this session, not with background agents.
  - Claude commits after I review each task.
  - Building on `main` is fine.

### 17. Backend and local database (commit `8587e29`)
- **AI did:**
  - Generated Spring Boot 4.2 on Java 25 with Spring Initializr.
  - Wrote the health test first. It failed (no database details in the health response), then passed after configuration.
  - Added Postgres 18 in Docker on port 5434.
- **Correction:** the generated test database image was `postgres:latest`; pinned to `postgres:18-alpine` to match Docker Compose.

### 18. Frontend shell (commit `150326a`)
- **AI did:**
  - React + Vite + Mantine + TanStack Query.
  - Tests use MSW as a fake backend; an unexpected request fails the test.
  - Header badge showing backend health, written test-first: 3 tests (up, reported down, unreachable).
- **AI worry that turned out unfounded:** it expected MSW 3 and planned for possible changes. npm installed MSW 2.15 (and Vitest 4), probably the newest versions compatible with the rest, so the planned code worked as written.

### 19. End-to-end check and README (commit `369f1e0`)
- **AI did:**
  - Ran database, backend and frontend together and confirmed the health check through the frontend's proxy.
  - Stopped the backend: the proxy returned 502, which the badge shows as "Backend unavailable".
  - Wrote the README run steps and followed them.
- **Time spent on slice 1:** about 13 min (13:33–13:46, from commit times).

---

## 2026-12-16: slice 2, foundations

### 20. Slice 2 plan (commit `a03f8e6`)
- **AI proposed:** 6 tasks and 6 decisions:
  1. `GET /adjusters` needs no header.
  2. A local run loads sample data automatically.
  3. `Money` rejects more than 2 decimals instead of rounding.
  4. Each integration test is rolled back.
  5. Spring's own errors get a `code` too.
  6. The picker defaults to the first adjuster.
- **AI checked before writing code:** that Spring 7 names status 422 `UNPROCESSABLE_CONTENT` (the old name is deprecated), and that Mantine 9 has a test mode.
- **I decided:** confirmed all six decisions.

### 21. Database schema (commit `af9c402`)
- **AI did:**
  - All ten tables in one Flyway migration, with database-enforced rules:
    - exact money columns
    - reserve ≥ paid
    - allowed values for stages, markets and loss types
    - a unique message idempotency key
  - A shared `@IntegrationTest` annotation, so all integration tests reuse one Spring context and one Postgres container.

### 22. Sample data (commit `6d130b1`)
- **AI did:**
  - 3 adjusters, 6 repairers and 25 claims across six markets, loaded only by the `local` profile.
  - Demo claim MC-2026-0012 has two estimates (₹62,000, then ₹85,000) against a ₹70,000 reserve.
  - Other claims cover each warning, and claim 14 has a failed message to the repairer that always fails.
  - A test loads the sample data the way a local run does, so a broken seed file fails the build.

### 23. Money type (commit `a8144c7`)
- **AI did:**
  - `Money` with exactly two decimals.
  - It rejects an amount like `10.005` instead of silently rounding, and refuses to combine different currencies.
  - 8 unit tests that run in 0.05 s with no Spring.

### 24. Error format, adjusters API, `X-Adjuster-Id` (commit `f4d52b4`)
- **AI did:**
  - Every error is RFC 9457 problem details with a `code`.
  - A missing, non-numeric or unknown adjuster gets 401 `UNKNOWN_ADJUSTER`.
  - Updated design.md for decision 1.
  - Backend at 21 tests.

### 25. Frontend sends the chosen adjuster (commit `97335a9`)
- **AI did:**
  - Chosen adjuster kept in `localStorage`, read with React's `useSyncExternalStore`; no global state library.
  - The API client adds `X-Adjuster-Id` once someone is chosen.
  - Ran the type check a task earlier than planned so test-file type errors would surface sooner.

### 26. "Working as" picker (commit `d7d2f26`)
- **AI mistake, caught by a failing test:**
  - The planned tests found the picker by its label, and failed with "Found multiple elements".
  - Root cause, from inspecting the failure output: Mantine gives both the input and its option list the label "Working as". The component itself was correct.
  - Fixed by changing only the test, to find the picker by role (`combobox`).
- **What the AI should have done:** it had noticed this risk while writing the plan and still planned the label-based query.
- **Time spent on slice 2:** about 19 min (13:46–14:05, from commit times), plus a journal catch-up committed at 14:20.

---

## 2026-12-16: slice 3, planning

### 27. Slice 3 plan (claim page)
- **AI tested before planning:** a throwaway experiment on a copy of the backend, checking what springdoc actually produces. It found:
  - JSpecify `@Nullable` is ignored.
  - Nullable object fields come out as `{"type": "null", "$ref": …}`, which no value can satisfy.
  - No field is marked required, so every generated TypeScript field would be optional.

  The plan adds a contract customizer. The AI confirmed in the experiment that it gives correct types: required fields, `X | null` where nullable. It also confirmed springdoc 3.3.0 is built against Spring Boot 4.2.0, so the fallback in ADR 0013 isn't needed.
- **AI fixed its own plan after writing it:** an unused import (with a note telling the reader to delete it, instead of just removing it), and an odd button label for a stage that is never a target.
- **AI proposed:** 7 tasks and 8 decisions, including:
  - The estimate-gap warning shows only before a decision.
  - Amounts travel as strings in JSON.
  - Blocked reasons appear as visible text, not hover tooltips.
- **I decided:** started Task 1 without changing any of the 8 decisions.

### 28. The journal fell behind
- **What happened:** I noticed the journal hadn't changed during slices 1 and 2 and asked about it. Only the design-session entries existed. The AI had ended every task with "review, journal, commit", but only the commits happened, and it never pointed out that the journal was falling behind.
- **I decided:** the AI adds a factual entry at the end of every task, before asking to commit. I add my reasoning.
- **Why (my reasoning):** The journal is mandatory, and writing it at the end from memory loses detail and accuracy. A factual entry from the AI after every task, plus my reasoning, keeps it true to what happened.

---

## 2026-12-16: slice 3, claim page

### 29. Coverage warnings
- **Asked:** start slice 3, Task 1.
- **AI did:**
  - Wrote 11 unit tests first: they failed to compile because the types didn't exist.
  - Then wrote `CoverageChecker` and its types in the policies module, and all 11 tests passed in 0.06 s.
  - Rules covered:
    - policy not active
    - incident outside the policy period, with the first and last day counted as inside
    - loss not covered by the cover type
    - estimate over the limit
    - estimate over the reserve, only before a decision (plan decision 1)
    - excess applies, as information
- **Deviations from the plan:** none.

### 30. Liability exposure
- **Asked:** commit Task 1 and start Task 2.
- **AI did:**
  - Wrote 6 unit tests first: they failed to compile.
  - Then wrote `Exposure` in the assessments module:
    - outstanding = reserve − paid
    - potential = limit − excess − paid
    - neither goes below zero
    - both are zero for Declined or Closed claims
    - mixing currencies throws
  - All 6 tests passed in 0.05 s.
- **AI note:** for Declined or Closed claims the method returns zeros without checking the currencies against each other. That's harmless, since nothing is calculated, but it means a currency mismatch on a closed claim would go unnoticed.
- **Deviations from the plan:** none.

### 31. Claim lifecycle rules
- **Asked:** commit Task 2 and start Task 3.
- **AI did:**
  - Wrote 6 unit tests first: they failed to compile.
  - Then wrote `ClaimLifecycle` in the claims module: the next stages from each stage, exactly as approved in the design.
  - Blocked moves, each with a reason:
    - Approve without an accepting assessment
    - Approve without a reserve
    - Settle with nothing outstanding
  - All 6 tests passed in 0.04 s.
- **AI note:** the "reason required" rules for Decline and reopen don't block a move. They're checked when the move is made (slice 4), so the button stays enabled and the dialog asks for the reason.
- **Deviations from the plan:** none.

### 32. API contract file and generated frontend types
- **Asked:** commit Task 3 and start Task 4.
- **AI did:**
  - Wrote the contract test first. It failed with 404: no `/v3/api-docs` yet.
  - Added springdoc 3.3.0 and a config that:
    - marks every field required
    - writes nullable object fields in the valid OpenAPI 3.1 form
    - documents `X-Adjuster-Id` on endpoints that need it
  - Generated `contract/openapi.json`, and moved the test-only endpoint out of `/api/v1` so it isn't in the contract.
- **Changes to the plan the AI made, after looking at the generated file:**
  - Response content type was `*/*`. Set to `application/json` with one setting.
  - `operationId` was `list`, taken from the method name. It would become `list_1`, `list_2`… as more controllers arrive, depending on load order. Renamed the method `listAdjusters`, and updated the Task 5 plan to use `getClaim` and `listEstimates`.
  - The drift test caught both changes ("The API no longer matches contract/openapi.json"), which shows the safety net works.
- **AI mistake, a blocker:**
  - `npm install -D openapi-typescript` failed. The tool needs TypeScript 5, and the project uses TypeScript 7 (chosen by the Vite template).
  - The AI hadn't checked this when planning: in its springdoc experiment it installed the generator in an empty folder, where the clash couldn't show.
  - It stopped, found the cause in the npm log, and tested running the generator separately through `npx` before asking.
- **I decided:** run the generator through `npx` with a pinned version (`openapi-typescript@7.13.0`). It gets its own TypeScript 5, and the app keeps TypeScript 7. Other options considered:
  - a separate tools package with its own lockfile
  - downgrading the app to TypeScript 5.9
  - forcing the install (the AI advised against this)
- **Result:**
  - The picker now uses the generated `AdjusterResponse` type.
  - README has an API contract section (including why the generator runs through `npx`) and lists `contract/` in the layout.
  - Backend 45 tests and frontend 9 tests pass; build and lint are clean.

### 33. Claim detail and estimates API
- **Asked:** commit Task 4 and start Task 5.
- **AI did:**
  - Wrote a test-data helper and 9 API tests first. All 9 failed (404, the endpoints didn't exist).
  - Then built `GET /api/v1/claims/{id}` and `GET /api/v1/claims/{id}/estimates`. The claims module asks the policies module for the policy and the assessments module for the approval fact, through their public services. Their repositories are package-private, so the compiler stops any module reaching into another's tables.
  - Added a sample-data test: all 25 sample claims load through the API, and between them they show all six warnings.
  - The contract test caught the new endpoints, and the contract and frontend types were regenerated. Nullable fields come out as `X | null` in TypeScript, as designed.
- **Test results:** backend 55, frontend 9, type check clean.
- **Problem found, cause investigated:**
  - The first run of the new tests failed: the application couldn't start because Flyway got `java.io.EOFException` connecting to the test database. Two reruns passed 9/9.
  - The AI looked at the Testcontainers library and confirmed it already waits for Postgres to log "ready" twice, so the database itself was ready.
  - The most likely cause is Docker Desktop on macOS dropping the first connection through its port forwarding. Frequency: once in about 12 test-container starts so far.
  - The AI brought me three options: retry the connection at startup, add extra test-only wait checks, or leave it.
- **I decided:** retry the first database connection at startup (`spring.flyway.connect-retries=3`). This also helps a real local run where the app starts before the Docker database is ready.
- **Verified:** the full suite passes (55/55) with the setting. That run didn't hit the intermittent failure, so this shows the setting is harmless. That it prevents the failure is reasoned from the cause, not yet demonstrated.
- **Hibernate check:** the new entities passed Hibernate's schema validation against the real database on the first try, including the `char(3)` currency mapping the plan flagged as a risk.

### 34. Frontend routing, formatting and labels
- **Asked:** start Task 6.
- **AI did:**
  - Wrote 10 tests first (formatting, stage action labels, retry policy). They failed because the modules didn't exist, then all passed on the first run of the implementation.
  - Formatting uses `en-IN`:
    - ₹1,20,000 and ₹1,25,00,000
    - paise only when there are some
    - other currencies keep their code (SGD 4,200)
    - dates as 02 Dec 2026, read as UTC so the day never shifts
  - Label maps are typed from the generated contract types, so a new stage added in the backend fails the frontend type check until it gets a label.
  - Query client that never retries a 4xx error.
  - React Router with a placeholder home page linking to the demo claim.
  - Frontend at 19 tests; build and lint clean.
- **AI planning gap, no harm done:** the plan said React Router 8. npm installed 7.18, because version 8 needs Node 22.22 or later and this machine runs Node 20.20. The planned code works the same on version 7.
- **Pattern worth noting:** this is the third time the AI looked up a package's newest version without checking whether it would work here:
  - MSW: harmless.
  - openapi-typescript: blocked Task 4.
  - React Router: harmless.

  Checking engine and peer requirements when planning would have caught the openapi-typescript clash before building.

### 35. Claim page
- **Asked:** commit Task 6 and start Task 7.
- **AI did:**
  - Wrote 6 page tests first, using a demo-claim fixture typed from the generated contract, so the fixture can't drift from the API without a type error. They failed because the page didn't exist.
  - Then built the page, and all 25 frontend tests passed on the first run:
    - **Header:** stage buttons, with blocked moves disabled and their reason shown as text (plan decision 3).
    - **Warnings:** each with its amount in Indian format.
    - **Panels:** incident, policy and coverage, money.
    - **Repair estimates:** loaded separately. If they fail, that panel shows Retry and the rest of the page still works.
    - **Unknown claim:** "Claim not found".
  - Build and lint clean.
- **Checked against the real app with the sample data,** through the frontend's proxy:
  - MC-2026-0012 matches the plan exactly (warnings ₹15,000 and ₹5,000, potential ₹4,95,000, Approve blocked).
  - Claim 8 shows "Policy was cancelled".
  - Claim 22 is in AED.
  - Claim 999 gives 404.
- **Deviations from the plan:** none.
- **Time spent on slice 3:** about 21 min (14:20–14:41, from commit times).

---

## 2026-12-16: slice 4, stage changes and edit conflicts

### 36. Slice 4 plan
- **Asked:** commit Task 7 and write the slice 4 plan.
- **AI applied the lesson from entry 34:** before writing any code into the plan, it checked against the installed versions that every library feature the plan uses exists:
  - Mantine `Modal`, `Textarea`, `TextInput`, `Timeline`
  - TanStack `queryOptions`
  - Spring's `handleMethodArgumentNotValid`, `ObjectOptimisticLockingFailureException` and MockMvc's `isUnprocessableContent()`

  Slice 4 needs no new packages, so there are no version clashes this time.
- **AI caught in its own plan before handing it over:**
  - journal entry numbers hard-coded into the task steps (they'd be wrong as soon as anything else was logged)
  - an unrealistic error message in a test
- **AI proposed:** 4 tasks and 7 decisions, including:
  - History shows status changes only; assessments get their own panel in slice 5.
  - The claim response gains a suggested payment amount, `money.payable`.
  - No new error codes beyond the design.
  - The dialog captures the claim version when it opens.
  - The conflict message appears inside the dialog, keeping the typed input.
  - The two-adjuster demo needs a private window, because the chosen adjuster is shared across normal tabs through `localStorage`.
- **I decided:** started Task 1 without changing any of the 7 decisions. That keeps `localStorage` and the private-window demo, rather than switching to per-tab storage.

### 37. Suggested payment amount and shared rule checking
- **Asked:** commit the plan and start Task 1.
- **AI did:**
  - Wrote the unit tests first; they failed to compile on 5 missing pieces.
  - Added `Money.percent` (the one place money is rounded, half-up, and documented as such) and `Money.min`.
  - Added `Payable`: approved × liability % − excess, never below zero, never more than outstanding.
  - Gave each blocked stage an error code, and added "reason required" for Decline and Reopen.
  - Wrote the payable API test first. It failed because the field didn't exist yet.
  - Moved the rule evaluation out of the read service into `ClaimEvaluator`, so the stage change endpoint (Task 2) checks moves against exactly the same facts the page shows.
- **Safety net worked:** after the contract update, the frontend's type check failed. The demo-claim test fixture was missing the new `payable` field. Generated types catching a backend change before any test ran is what ADR 0013 was for.
- **Result:** backend 63 tests, frontend 25 tests, build clean. All 25 sample claims still load through the refactored code.
- **Deviations from the plan:** none.

### 38. Stage change endpoint
- **Asked:** commit Task 1 and start Task 2.
- **AI did:**
  - Wrote 13 API tests first; all 13 failed because there was no endpoint.
  - Then built `POST /api/v1/claims/{id}/transitions`. One transaction:
    1. check the version
    2. check the stage rules from the shared evaluator
    3. check the reason
    4. record the payment (Settle)
    5. release the reserve (Decline, Close)
    6. write history
    7. flush, so Hibernate's own version check catches a save racing ours
  - All 13 passed on the first run:
    - success with history
    - stale version (409 with who and when)
    - the same change sent twice (409)
    - not a next stage
    - no assessment
    - no reason to decline or reopen
    - decline releasing the reserve
    - settle with payment
    - overpayment
    - payment missing
    - close releasing the rest of the reserve
    - invalid fields
  - Contract updated; backend at 76 tests.
- **AI mis-prediction:** the plan said the tests would first fail with 405 (method not allowed). They failed with 404, because Spring answers 404 for a POST to a path with no handler at all. Harmless: they still failed for the right reason, a missing endpoint.
- **Not tested, as the plan stated:** the split-second race between the version check and the database write. It's handled (JPA's version check maps to the same 409), but the timing can't be reproduced reliably in a test.
- **Deviations from the plan:** none apart from the mis-prediction above.

### 39. History endpoint and panel
- **Asked:** commit Task 2 and start Task 3.
- **AI mistake in its own plan, caught by running the tests before writing code:**
  - Of the two planned history tests, the "unknown claim → 404" test **already passed** before the endpoint existed. Spring returns its own 404, with the same `NOT_FOUND` code, for a missing endpoint, so the test couldn't tell "no such claim" from "no such endpoint".
  - The AI strengthened it to also check our own message ("No claim with id 999999"). It then failed for the right reason: Spring's message was "No static resource …".
  - The AI also checked the earlier claim-detail 404 test, which already checks the message, so it was fine.
- **AI did:**
  - `GET /api/v1/claims/{id}/history`: stage changes newest first, with who made each one.
  - Frontend history panel as a timeline. It loads separately with its own error state, like estimates.
  - Existing page tests now also serve history data. Without that, MSW's "unexpected request fails the test" rule would have broken them.
  - design.md updated for plan decisions 1 and 2: history is stage changes only, and the claim includes a payable amount.
- **Result:** backend 78 tests, frontend 26 tests, build and lint clean.
- **Deviations from the plan:** the strengthened not-found test.

### 40. Stage dialog with conflict handling
- **Asked:** commit Task 3 and start Task 4.
- **AI did:**
  - Wrote 5 tests first (`sendJson` and four dialog scenarios); all 5 failed.
  - Then built:
    - `sendJson`.
    - A shared claim query that the dialog uses to reload.
    - A mutation that writes the returned claim straight into the page and refreshes history.
    - The stage dialog. It captures the claim version when it opens (plan decision 4), requires a reason for Decline and Reopen, and pre-fills the payment and payee for Settle. A 409 appears inside the dialog with "Reload claim", and the typed reason stays through both the 409 and the reload. A 422 shows the server's reason.
  - All 31 frontend tests passed on the first run; build and lint clean.
- **Checked against the real backend** (fresh sample data, through the frontend's proxy):
  - **Claim 13:** Vikram moved it to Awaiting info. Ananya's Decline with the old version got 409 "changed by Vikram Mehta at …". Retrying with the new version got 422 "A claim that is awaiting info can't move to declined", so the server re-checks the rules against the new state.
  - **Claim 15** (50% liability): suggested payment ₹35,000 (₹80,000 × 50% − ₹5,000 excess). Settling it left outstanding at ₹0.
  - History lists each change with who made it.
  - Claims 2 and 4 were left untouched for my browser check.
- **Deviations from the plan:** none. The scripted check on claims 13 and 15 is an extra.
- **Time spent on slice 4:** about 18 min (14:41–14:59, from commit times).

---

## 2026-12-16: slice 5, assessments

### 41. Slice 5 plan
- **Asked:** commit Task 4 and write the slice 5 plan.
- **AI checked the two unknowns before planning around them:**
  - The Mantine components the form needs (`SegmentedControl`, `NumberInput`, `Checkbox`) exist in the installed version.
  - Hibernate can map the `text[]` column that lists acknowledged warnings. The AI ran a throwaway test on a scratch copy of the backend: the app started (schema validation passed) and a stored list read back correctly. The scratch copy was then deleted.
- **AI proposed:** 4 tasks and 7 decisions, including:
  - Assessments get their own endpoint and panel instead of being embedded in the claim.
  - A new `WRONG_STAGE` error code.
  - A Decline must have an approved amount of 0.
  - The new reserve starts at the current reserve, with no calculated suggestion.
  - Every assessment increases the claim version.
  - The slice 4 conflict message becomes a component shared by both dialogs.
- **I decided:** started Task 1 without changing any of the 7 decisions.

### 42. Assessment rules
- **Asked:** commit the plan and start Task 1.
- **AI did:**
  - Wrote 10 unit tests first; they failed to compile.
  - Then wrote the pure `AssessmentRules` (assessments module), which checks a submitted assessment in this order:
    1. liability % (Partial 1–99; Accept and Decline must not send one)
    2. Decline approves ₹0
    3. new reserve not below the amount already paid
    4. a changed reserve needs a reason
    5. every Warning acknowledged, with the missing ones listed for the UI
  - Let `RuleViolationException` carry extra details, and gave `ValidationFailedException` a `field()` for tests.
  - The 10 new tests passed in 0.05 s. The 13 stage-change tests still pass, confirming the exception change broke nothing.
- **Deviations from the plan:** none.

### 43. Record and list assessments
- **Asked:** commit Task 1 and start Task 2.
- **AI did:**
  - Wrote 8 API tests first; all 8 failed with 404.
  - Then built `POST` (returns 201) and `GET /api/v1/claims/{id}/assessments`. Recording runs in one transaction:
    1. version check
    2. stage check (`WRONG_STAGE`)
    3. which warnings need acknowledging, from the shared evaluator
    4. `AssessmentRules`
    5. save the assessment and the claim's new reserve together, then flush
  - Moved the version check into one method shared by stage changes and assessments; the 13 stage-change tests still pass.
  - Moved the amount format into one shared constant used by both request types.
- **Test results:**
  - Recording the demo-like claim's assessment (reserve ₹70,000 → ₹85,000, estimate warning acknowledged) removes the estimate warning, suggests ₹80,000 to pay, and enables Approve.
  - A refused assessment (warning not acknowledged) writes nothing: no assessment row, reserve unchanged. That's the practical proof that the two writes go together (plan decision 7).
- **Contract and design:** contract and types regenerated (POST documented as 201, operation names unique). design.md updated: the claim no longer embeds the current assessment, there's a new `GET …/assessments` row, and `WRONG_STAGE` is in the error list.
- **Result:** backend 96 tests; frontend builds.
- **Deviations from the plan:** none.

### 44. Assessment panel
- **Asked:** commit Task 2 and start Task 3.
- **AI did:**
  - Wrote the page test first. It failed, and the type check flagged the test fixture's `Assessment` type as missing, before any code existed.
  - Then built the assessment panel. It shows the current decision (liability and share, approved repair cost, reserve set, reasons, notes, who and when), with earlier assessments listed underneath, since assessments are never edited.
  - It loads separately with its own error state, like estimates and history, and sits between estimates and history, following the review flow.
  - Updated the existing page tests to serve assessments. The test server fails any request it doesn't expect, so they'd have broken otherwise.
- **Result:** frontend 32 tests; build and lint clean.
- **Deviations from the plan:** none.

### 45. Record-assessment dialog
- **Asked:** commit Task 3 and start Task 4.
- **AI did:**
  - Wrote 4 dialog tests first; all failed because there was no "Record assessment" button.
  - Moved the conflict message out of the stage dialog into a shared `ConflictAlert`; the 4 stage-dialog tests still pass with it.
  - Built the record-assessment dialog:
    - **Liability:** Accept / Partial / Decline, with the share % only for Partial.
    - **Approved repair cost:** pre-filled from the latest estimate, and hidden for Decline.
    - **New reserve:** pre-filled with the current reserve; a reason is asked for only when it changes.
    - **Warnings:** one checkbox per Warning (information notes don't need one).
    - **Notes.**
    - **Conflicts:** the shared conflict message, with the form kept.
  - All 36 frontend tests passed on the first run; build and lint clean.
- **Checked against the real backend** (fresh sample data, claim 2):
  - assessment recorded (201), Approve then allowed
  - approved
  - settled with the suggested ₹33,000 (₹38,000 − ₹5,000 excess)
  - closed, with the reserve released to the amount paid and outstanding ₹0

  Seeded claim 6's stored warning list read back correctly from real data. Claim 12 was left untouched for my browser demo.
- **AI observation, not changed:** after settlement the claim still reports `payable`, the formula capped at what's outstanding (₹7,000 on claim 2). No screen shows it, since a settled claim can only be closed, but an API reader might take it as "pay another ₹7,000". The option is to only report `payable` while a claim is Approved.
- **My decision on the observation:** restrict `payable` to Approved claims (entry 46).
- **Deviations from the plan:** none. The scripted chain on claim 2 is an extra.
- **Time spent on slice 5:** about 16 min (14:59–15:15, from commit times), including the suggested-payment change.

### 46. Suggested payment only while Approved
- **Asked:** restrict `payable` to Approved claims, following the AI's observation in entry 45.
- **AI did:**
  - Checked first which tests depended on `payable`:
    - one on an Approved claim: still valid
    - one on an Under review claim after an assessment: expected ₹80,000, which must now be null
    - frontend: only the Settle dialog uses it, and only from Approved, so unaffected
  - Wrote the tests first: a new one (a Settled claim with ₹5,000 outstanding suggests no payment) and the changed assertion. Both failed.
  - Then the one-line rule in the shared `ClaimEvaluator`: suggest a payment only when the claim is Approved, which is the only time one can be made.
  - Updated design.md.
- **Result:** backend 97 tests. The contract didn't change, because `payable` was already nullable.
- **Why (my reasoning):** An API field that suggests a payment should only appear when a payment can actually be made. Showing ₹7,000 'payable' on a settled claim invites a wrong second payment.

---

## 2026-12-16: slice 6, caseload and workload

### 47. Slice 6 plan
- **Asked:** commit the `payable` change and write the slice 6 plan.
- **AI checked the unknowns before planning around them:**
  - The Mantine components the page needs (`Pagination`, `MultiSelect`, `Select`, `Table`, `UnstyledButton`) and hooks (`useDebouncedValue`, `useInterval`) exist in the installed versions, and so does `useSearchParams` in React Router.
  - The SQL the list relies on (`left join lateral` for the latest estimate, `ilike`, `greatest`) ran against the local sample data and found MC-2026-0012.
  - Tests with sample data run in their own Spring context with their own database container, so the 25 sample claims can't leak into the caseload tests' counts. (AdjusterApiTest, which expects exactly 2 adjusters, already relies on this.)
- **AI corrected its own first draft** when it checked the draft against the code and design:
  - The draft computed each claim's age in the browser; the approved design (section 5) has the API return age in days. The plan now follows the design and uses the existing `Clock` bean.
  - Two other small fixes: the draft cited the wrong design section, and it had a lint-suppression comment for a rule this project's linter doesn't have.
- **AI proposed:** 4 tasks (list endpoint; workload endpoint; caseload page; workload strip) and 7 decisions, including:
  - The caseload and workload are read-only SQL queries joining other modules' tables: a documented exception to "each module reads only its own tables", recorded in design.md.
  - The outstanding and potential formulas therefore exist in SQL as well as in `Exposure`, with a test comparing both on all 25 sample claims.
  - Warning count counts Warnings only, using the existing `CoverageChecker`.
  - Default view: my claims, active stages, longest-waiting first. Filters, sort and page live in the URL.
  - The workload strip ignores the list's filters.
- **Expected test counts:** backend 97 → 113, frontend 36 → 42.
- **I decided:** started Task 1 without changing any of the 7 decisions.

### 48. Caseload list endpoint
- **Asked:** commit the plan and start Task 1.
- **AI did:**
  - Let tests set a claim's type, claimant name, reported time, incident date and currency. The reported time now defaults to a fixed moment instead of `now()`; no existing test read it.
  - Wrote 13 API tests first. All 13 failed with 404, as the plan predicted.
  - Then `GET /api/v1/claims`:
    - **The SQL (`CaseloadQuery`):** one read-only query joining claim, policy, adjuster and the latest estimate.
      - Only the filters present become conditions.
      - The sort column comes from a fixed list, so request text never reaches the SQL.
      - `%` and `_` in a search are matched literally.
    - **`CaseloadService`:**
      - validates `page`, `size`, `sort` and `assignedTo` (400 `VALIDATION_FAILED` on the field)
      - works out each row's age in days with the shared clock
      - counts Warnings with the existing `CoverageChecker`
- **Result:** all 13 passed on the first run. Backend 110 tests (97 + 13), frontend 36, build clean.
- **Deviation from the plan:** the plan regenerated the API contract only in Task 2. But the new endpoint made the contract check fail (109 of 110), so this commit would have broken the build. The AI regenerated the contract and the frontend types in this task; both changes are additions only. The lesson: a task that changes the API regenerates the contract in the same task.

### 49. Workload totals, and SQL checked against Java
- **Asked:** commit Task 1 and start Task 2.
- **AI did:**
  - Wrote 2 workload tests first: counts for every stage, and totals per currency with INR first and SGD on its own line. Both failed with 400 as predicted: "workload" was routed to the claim-by-id endpoint.
  - Added the consistency test the plan called for. It compares the list's outstanding, potential and warning count with the claim page's, on all 25 sample claims. It passed straight away, so the SQL money rules already agreed with the Java ones. As the plan said, it's a guard against future drift, not a test-first test.
  - Then `GET /api/v1/claims/workload`:
    - counts per stage, with stages that have no claims filled in as 0, in lifecycle order
    - totals per currency, summed in SQL and never added across currencies
  - Regenerated the contract and frontend types; both changes are additions only.
  - Updated design.md:
    - section 3: the read-only exception to table ownership
    - section 5: the fields each caseload row actually returns
  - Ran the totals query read-only on my local database: Ananya has 11 INR claims (₹6,85,000 outstanding, ₹36,85,000 potential) and no other currency.
- **Result:** backend 113 tests (110 + 3), as the plan predicted; frontend 36, build clean.
- **Deviations from the plan:** none. (The contract had already been regenerated once, in Task 1.)

### 50. Caseload page
- **Asked:** commit Task 2 and start Task 3.
- **AI did:**
  - Wrote 5 page tests first; they failed because the page didn't exist yet.
  - Then the page at `/claims`:
    - **Controls:** a Mine/All switch, stage and type filters, a search box, and sortable column headers (a second click flips the direction).
    - **Paging,** plus "Updated N s ago" with a Refresh button, and the loading, error and empty states. The empty state has a "Clear filters" button.
    - **URL:** filters, sort and page are read from the URL and written back to it. The plain `/claims` URL is the default view.
    - **Adjuster column:** appears only in the All view.
    - **Opening a claim:** clicking a row or claim number opens the claim.
  - `/` now redirects to `/claims`, and the placeholder page is gone.
  - A stage change or a new assessment now marks the caseload and workload as out of date, so they reload.
  - All 5 tests passed on the first run.
- **Lint caught 2 problems in the plan's own page code; the AI fixed both instead of leaving warnings:**
  - `Date.now()` was called on every render. It's now called once, for the starting value.
  - The search used an effect that read the current view without declaring it. The search box now calls a delayed function directly: 300 ms after typing stops, it updates the URL, starting from the URL as it is at that moment. "Clear filters" also cancels a search that hasn't run yet.
  - The AI added 1 test for this: typing "iyer" sends one search, not one per keystroke.
- **Plan error:** the plan assumed the claim page has a "Back to the caseload" link. It only appears on the "Claim not found" message, and now points to `/claims`. On a loaded claim, the way back is the header title or the browser's Back button.
- **AI observation, not changed:** a back link on the claim page would make the demo flow smoother. It wasn't in the plan, so it's my call.
- **Result:** frontend 42 tests (36 + 6), build clean, lint clean with 0 warnings. Backend unchanged at 113.
- **Deviations from the plan:** the search works through a delayed function instead of an effect, and there is 1 extra test. So the frontend count after Task 4 should be 43, not the planned 42.

### 51. Back link from a claim to the caseload
- **Asked:** commit Task 3 and add the back link (my answer to the observation in entry 50).
- **AI chose one detail itself:** a plain `/claims` link would lose the filters. So the link returns to the caseload view the claim was opened from, with its filters and sort. When a claim is opened directly, the link goes to the default view.
  - **How:** the caseload table passes its URL query along when it opens a claim, and the link reads it back.
  - **"Claim not found":** its link works the same way.
- **AI did:** wrote 2 tests first, and both failed:
  - a claim opened directly links to `/claims`
  - a round trip through the real claim page: open a claim from a list filtered by "iyer" and sorted by outstanding, click the back link, and get the same search and sort back
- **Result:** frontend 44 tests, build and lint clean.
- **Why (my reasoning):** Adjusters work down a filtered list, open a claim, then go back for the next one. Losing the filters each time would make the caseload frustrating to use.

### 52. Workload strip
- **Asked:** start Task 4.
- **AI did:**
  - Wrote the strip test first; it failed as expected.
  - Then the strip, above the filters:
    - one badge per stage that has claims
    - one line per currency with outstanding, potential and the number of claims, so currencies are never added together
- **AI test mistake, caught by the run:** the test checked that no "Declined" text appears anywhere on the page. But the stage filter's dropdown lists every stage and stays in the page while closed. The strip is now a labelled "Workload" region (which also helps screen readers), and the test only looks inside it.
- **Checked against the real app** (my existing local data; not reset, because `docker compose down -v` would wipe it). The AI restarted the backend with the new code and called it through the frontend dev server as Ananya:
  - **Default view:** 8 claims, longest-waiting first, with ages from 54 days down to 3. MC-2026-0012 is unchanged: ₹70,000 outstanding, 1 warning.
  - **Search:** "iyer" finds only MC-2026-0012.
  - **All, sorted by outstanding:** mixes adjusters; the largest is ₹3,00,000.
  - **Workload for All:** INR (21 claims), AED (2) and SGD (2) on separate lines.
  - **An unknown sort:** 400 naming `sort`.
- **AI observation, not changed:** MC-2026-0010 shows potential ₹1,47,500, below its outstanding ₹1,50,000. The formula is right: the policy limit is ₹1,50,000 and the excess ₹2,500, so the reserve is ₹2,500 above the most the policy can pay. No warning says so. The claim page has shown the same numbers since slice 3; sorting just makes it easier to spot.
- **My decision on the observation:** no new warning.
- **Result:** frontend 45 tests (36 + 9: the 6 planned, the 1 extra search test from entry 50, and the 2 back-link tests from entry 51). Backend 113. Build and lint clean.
- **Deviations from the plan:** no database reset before the check, and the strip test is scoped to the strip.
- **Time spent on slice 6:** about 33 min (15:15–15:48, from commit times).
- **Why (my reasoning):** The numbers are correct, and the case is rare. Adding a new warning rule at the end of the build wasn't worth the time or the risk, so it's recorded as a known gap instead.

---

## 2026-12-16: slice 7, repairer messaging

### 53. Slice 7 plan
- **Asked:** commit the back link and workload strip as one commit, skip the over-limit reserve warning, and write the slice 7 plan.
- **AI read before planning:**
  - design.md sections 5 and 6, ADR 0007 and the roadmap's slice 7 section
  - the existing `repairer_message` table and its constraints
  - the sample data: Speedline Motors (repairer 4) fails, and claims 14 and 16 use it; claim 14 already has a Failed message; 6 of the 25 claims have no repairer
- **AI checked the unknowns before planning around them:**
  - **Frontend tests:** four of them render the whole claim page, and each will need a messages handler.
  - **`crypto.randomUUID`:** works in the frontend test environment. The AI checked with a throwaway test, then deleted it.
  - **Test gateway:** integration tests pick up `@Component` classes from test sources, so a scripted gateway can replace the fake one.
- **Two problems the AI found while planning, and designed around:**
  - **Tests can't observe the real background sender.** Each test runs in a transaction that is rolled back, which a background thread can't see. So tests call the sender directly with a chosen "now", and the 2-second schedule is off in tests. That also lets retry timing be tested without waiting 30 s. The schedule itself is checked against the running app.
  - **The sender could pick the same message twice in one run.** It finds the next due message with plain SQL, which doesn't make JPA save pending changes first. The plan saves them explicitly after each attempt.
- **AI corrected its own first draft:**
  - The message entity's state-change methods were in Task 1 but needed Task 2's retry schedule. They moved to Task 2, so the schedule is written test-first.
  - A TypeScript null check on the claim's repairer wouldn't have reached inside callbacks. It's now copied into a local constant first.
- **AI proposed:** 5 tasks (send and list; background delivery and Retry; replies; messages panel; simulated reply and the full demo check) and 8 decisions, including:
  - **Repeated sends:** settled by Postgres with `insert … on conflict do nothing`, so two simultaneous repeats need no error handling.
  - **One message per transaction:** a row is locked only while its own delivery runs. Delivery is at least once, recorded as a known gap.
  - **Every stage:** messaging is allowed at any stage.
  - **Three new error codes:** `NO_REPAIRER`, `MESSAGE_NOT_FAILED`, `WRONG_REPAIRER`.
  - **Revised estimates** are `{amount, currency}` in the claim's currency, and the reply text becomes the estimate's description.
  - **Idempotency key:** a new key whenever the draft text changes.
- **Estimate:** 75 min (the roadmap had 45). If time runs short, the design's cut order drops inbound replies (Tasks 3 and 5) first.
- **Expected test counts:** backend 113 → 138, frontend 45 → 53.
- **I decided:** started Task 1 without changing any of the 8 decisions.

### 54. Send and list repairer messages
- **Asked:** commit the plan and start Task 1.
- **AI did:**
  - Wrote 8 API tests first. All 8 failed, because nothing was mapped yet. The unknown-claim test checks the error text, so Spring's own 404 ("No static resource…") couldn't pass it by accident.
  - **Claims module:** added `ClaimDirectory`, read-only lookups that let other modules find a claim's number, repairer and currency without touching the claims tables.
  - **New messaging module:**
    - `RepairerMessage` maps the existing table.
    - `MessageQueue` holds the Postgres-specific SQL: an insert that does nothing if the claim already has that key, and the locking query the sender will use in Task 2.
    - `MessageService` and `MessageController` handle the rest.
  - **Sending:**
    - Returns 202 with the message in status Sending.
    - Repeating a send with the same key returns the original message, while the same key with different text gets 422 `IDEMPOTENCY_KEY_REUSED`.
    - A missing key gets 400 on `Idempotency-Key`, and a claim with no repairer gets 422 `NO_REPAIRER`.
  - Regenerated the contract and frontend types; both changes are additions only, and the contract documents the key header as required. Added `NO_REPAIRER` to design.md.
- **Result:** all 8 passed on the first run. Backend 121 tests, as the plan predicted; frontend 45, build clean.
- **Checked against the real app** (backend restarted with this code):
  - **Claim 12:** its seeded delivered message and reply read back correctly.
  - **Claim 14:** its seeded Failed message to Speedline Motors shows 5 attempts and the error.
  - **A claim with no repairer** (MC-2026-0003) is refused with `NO_REPAIRER`. Nothing was stored.
- **Deviations from the plan:** none.

### 55. Background delivery, retries and Retry
- **Asked:** commit Task 1 and start Task 2.
- **AI did:**
  - **Tests first:** unit tests for the retry schedule and the fake gateway, a scripted test gateway, and 7 delivery tests. They failed to compile, as planned.
  - **Integration tests:** they switch the 2-second schedule off and set a 200 ms timeout.
  - **Then the delivery code:**
    - **`RetrySchedule`:** waits of 2, 4, 8 and 16 s, then Failed.
    - **The message's own state changes:** delivered, a failed attempt, re-queued.
    - **`FakeRepairerGateway`:** answers after 0.5–1.5 s, and always fails for repairer 4.
    - **`MessageDelivery`:** one message per transaction, at most 10 per run, each gateway call with a timeout.
    - **The 2-second schedule** and `POST /messages/{id}/retry`.
- **A test caught a gap in the plan:**
  - **What happened:** after Retry, the sender found nothing due (expected 1, got 0).
  - **Cause:** the same trap the plan guarded against inside the sender. Retry changes the message through JPA, and the queue's plain-SQL lookup doesn't see changes JPA hasn't written yet. In the running app the Retry request commits first, but inside a test's single transaction it doesn't.
  - **Fix:** instead of each caller remembering to write first, the queue's lookup now writes JPA's pending changes itself before it looks. The extra write in the sender was removed.
- **Result:** 19 messaging tests pass. Backend 132 tests, as the plan predicted; frontend build clean. The contract gains only the Retry endpoint.
- **design.md:** `MESSAGE_NOT_FAILED` added, and a known gap: a delivery that timed out may still have arrived, so a message can arrive twice.
- **Checked against the real app, early** (the plan had this in Task 5; it's the one thing tests deliberately don't cover):
  - **Sending:** a message sent on MC-2026-0009 (Western Express Garage) was Delivered within 3 s.
  - **Repeating the same send** returned 202, and the claim still had only one copy.
  - **Retry:** claim 14's Failed message to Speedline Motors went back to Sending. Its attempts then climbed 1 → 4 at growing gaps, and it was Failed again after 5, about 40 s later: the same state as its seed.
  - This left one new delivered message on MC-2026-0009 in my local data.
- **Deviations from the plan:** the write-before-lookup moved from the sender into the queue, and part of Task 5's real-app check was done now.

### 56. Replies from the repairer
- **Asked:** commit Task 2 and start Task 3.
- **AI did:**
  - Wrote 6 tests first. All 6 failed, because nothing was mapped yet. The two not-found tests check the error text, so Spring's own 404 couldn't pass them.
  - **Claims module:** `RepairEstimateService` saves a revised estimate for other modules, and refuses one in a different currency from the claim (`CURRENCY_MISMATCH`).
  - **Messaging module:** `POST /api/v1/integrations/repairers/{repairerId}/messages`.
    - It takes no adjuster header: the repairer's system calls it.
    - **Refusals:** an unknown repairer or claim number gives 404, and a claim assigned to a different repairer gives 422 `WRONG_REPAIRER`.
    - **A reply with a revised estimate:** the estimate is saved in the same transaction as the reply, so a refused estimate stores nothing. A test checks this.
  - Regenerated the contract (additions only) and added `WRONG_REPAIRER` to design.md.
- **Result:** all 6 passed on the first run, along with the 15 earlier messaging tests. Backend 138 tests, as the plan predicted; frontend build clean.
- **Checked against the real app:**
  - **Wrong repairer:** Coastal Motors replying on MC-2026-0009 is refused with `WRONG_REPAIRER`, explained by name.
  - **Unknown claim number:** 404.
  - **An SGD estimate on an INR claim** gets `CURRENCY_MISMATCH`, and nothing is stored.
  - **A plain reply** from Western Express Garage appears in MC-2026-0009's thread, after the message sent there in entry 55.
  - **Not tried here:** the revised-estimate path changes a claim's warnings, so it was left for Task 5's planned check.
- **Deviations from the plan:** none.

### 57. Messages panel
- **Asked:** commit Task 3 and start Task 4.
- **AI did:**
  - Wrote 6 tests first; they failed because the panel didn't exist yet.
  - Then the "Repairer messages" panel on the claim page, between Assessment and History:
    - **Each message** shows who sent it ("Ananya Rao to Sharma Auto Works" or "From Sharma Auto Works"), when, and a delivery badge (Sending, Delivered, Failed, Received).
    - **A failing message** says "Trying again" with the last error. A Failed one says how many attempts were made and why, with a Retry button.
    - **The message box:**
      - Sending clears it.
      - Every draft gets its own idempotency key, made fresh whenever the text changes. If a send fails, sending the same text again reuses the key; a test checks this.
    - **A claim with no repairer** says so, with no message box, and doesn't even fetch a thread.
    - **Polling:** the thread re-checks every 3 s while anything is Sending, and stops when nothing is. This is a small function with its own test.
  - `sendJson` can now send extra headers (needed for `Idempotency-Key`); the roadmap's shared names are updated.
  - The four tests that render the whole claim page now each answer the new messages request with an empty thread.
- **Result:** all 6 passed on the first run. Frontend 51 tests, as the plan predicted; build clean, lint with 0 warnings. Backend unchanged at 138.
- **Deviations from the plan:** none.

### 58. Simulated repairer reply, completing the demo flow
- **Asked:** commit Task 4 and start Task 5.
- **AI did:**
  - Wrote 2 tests first; both failed because there was no "Simulate repairer reply" button yet. The first renders the whole claim page and checks that a ₹95,000 revised estimate appears in the estimates once the reply is sent. The second checks that a reply with no estimate sends `revisedEstimate: null`.
  - **The dialog:** "Simulate repairer reply" opens it, with a reply box and an optional revised estimate in the claim's currency. A note says it calls the same integration endpoint the repairer's own system would.
  - **After a reply:** the whole claim reloads (estimates, warnings, messages), and so do the caseload and workload.
- **Result:** both passed on the first run. Frontend 53 tests, as the plan predicted; build clean, lint with 0 warnings. Backend 138.
- **Checked against the real app,** on MC-2026-0009 through the frontend's proxy, as the dialog sends it:
  - **Before:** reserve ₹30,000, latest estimate ₹28,500, one warning (incident outside the policy period).
  - **The reply:** from Western Express Garage, with a revised estimate of ₹60,000.
  - **After:**
    - ₹60,000 is the latest estimate, with the reply text as its description.
    - A new warning says the estimate exceeds the reserve by ₹30,000.
    - The caseload's warning count for the claim went from 1 to 2.
  - Delivery, failure, Retry, repeated sends and the reply refusals were already checked against the real app in entries 55 and 56.
- **Effect on my local data:** MC-2026-0009 now has a message, two replies and a ₹60,000 estimate. MC-2026-0012 is untouched. `docker compose down -v` followed by `docker compose up -d` restores fresh sample data.
- **Deviations from the plan:** none in this task. Across the slice:
  - The write-before-lookup moved into the queue (entry 55).
  - Most of the real-app check was done in Tasks 2 and 3, not here.
- **Time spent on slice 7:** about 30 min (15:48–16:18, from commit times).

---

## 2026-12-16: slice 8, documents

### 59. Slice 8 plan
- **Asked:** commit Task 5 and write the slice 8 plan.
- **AI read before planning:**
  - design.md's documents rows, error codes and known gaps
  - the roadmap's slice 8 section
  - the existing `document` table (no sample documents)
- **AI checked the unknowns before planning around them:**
  - **Spring 7.1:** has `CONTENT_TOO_LARGE` (413), `UNSUPPORTED_MEDIA_TYPE` (415) and `isContentTooLarge()` in its test API. Its upload-size handler can be overridden, so Spring's own limit can answer with our `FILE_TOO_LARGE` code.
  - **Mantine `FileInput`** works with the test library's upload helper.
  - **Found a test-environment trap:** a file sent through `fetch` in the frontend tests reaches MSW named "blob", with its contents replaced by the text "undefined". jsdom's `File` isn't the one Node's `fetch` understands; real browsers aren't affected. So the planned upload test checks the form the app hands to `fetch`, and the real-app check uploads a real file.
  - The AI ran these checks with throwaway tests and deleted them.
- **AI corrected its own first draft:**
  - It picked the category with the wrong role: existing tests treat Mantine's `Select` as a `combobox`.
  - One assertion could have passed too early: the uploaded file's name also shows in the file picker, so it now looks for the name in a table cell.
- **AI proposed:** 2 tasks (backend; panel with a real-app check) and 8 decisions, including:
  - **File type:** taken from the file's first bytes, not its name or the type the browser declares.
  - **Storage:** files are stored under generated names, so an uploaded name never becomes part of a path.
  - **File and record stay in step:** a rolled-back upload deletes its file, and a failed file delete keeps its record.
  - **One 10 MB setting,** shared by Spring's upload parser and the code check.
  - **Downloads** go through `fetch` with the adjuster header, saved as a blob.
  - **Delete** asks for confirmation.
- **Time estimates:** the revised slice estimates now add up to about 6 h 20 min, over the brief's 5-hour hard cap (first estimate: 4 h 50 min). The AI updated the roadmap's total to say so. Separately, it fixed the roadmap's slice 3 row, which still read "Written before slice 3".
- **Expected test counts:** backend 138 → 147, frontend 53 → 59. **Estimate:** 35 min.
- **I decided:** build slice 8 as planned instead of cutting documents, and started Task 1 without changing any of the 8 decisions.
- **Why (my reasoning):** Document management is one of the capabilities the brief lists, and cutting it would leave a visible hole. The plan was small, two tasks, so I kept it at basic depth rather than cutting it.

### 60. Upload, list, download and delete documents
- **Asked:** commit the plan and start Task 1.
- **AI did:**
  - **Tests first:** 9 tests, which failed to compile because nothing existed yet.
  - **Then the `documents` module:**
    - **File type:** recognised from the file's first bytes (`FileType`).
    - **Storage:** generated names under `{claimId}/`, with a check that every path stays inside the documents folder (`DocumentStorage`).
    - **Service and controller:** for upload, list, download and delete.
  - **Limits:** a file over 10 MB gives 413 `FILE_TOO_LARGE`, and another type gives 415 `UNSUPPORTED_FILE_TYPE`.
    - Spring's own upload limit, which stops oversize files before the code sees them, now answers with the same code and message.
    - Both read the single `spring.servlet.multipart.max-file-size=10MB` setting.
  - **Settings:** stored files live under `backend/data/` (git-ignored), and tests use `target/test-documents`.
- **Result:**
  - All 9 passed on the first run. Backend 147 tests, as the plan predicted; frontend build clean.
  - After the full suite, **0 files** were left in the test folder: every test upload was rolled back, and its file deleted with it.
- **The contract needed the plan's fallback:** springdoc listed `category` as a query parameter and didn't mark `file` as required. The upload now describes its multipart body with a small contract-only record (`DocumentUploadForm`), and the contract shows a required body with `file` (binary) and `category` (its four values). The contract change is additions only.
- **Checked against the real app now** (planned for Task 2; this is the one path tests can't reach, because they skip Spring's upload parser). On MC-2026-0009, through the frontend's proxy:
  - **Round trip:** a real PDF uploaded, stored under a generated name, and downloaded byte-for-byte identical, with its original name in the download header.
  - **An 11 MB file** was stopped by Spring's own limit with 413 `FILE_TOO_LARGE`.
  - **A text file named `.pdf`** got 415 `UNSUPPORTED_FILE_TYPE`.
  - **Delete:** returned 204, the list is empty, and the file is gone from disk. Nothing was left behind.
- **Deviations from the plan:** the contract fallback was needed, and the backend half of Task 2's real-app check was done now.

### 61. Documents panel
- **Asked:** commit Task 1 and start Task 2.
- **AI did:**
  - Wrote 6 tests first: 5 for the panel and 1 for the file-size format. They failed because the panel and the format didn't exist yet.
  - Then the Documents panel, right after Repair estimates. Each document shows its name, category badge, size, who uploaded it and when.
    - **Download** fetches the file with the adjuster header and saves it under its original name.
    - **Delete** asks for confirmation first.
    - **Uploading:** you pick a file (the picker offers only PDF, JPEG and PNG) and a category, then press Upload, which stays disabled until both are chosen and while an upload runs. A refused upload shows the server's reason, for example "Only PDF, JPEG and PNG files can be uploaded".
  - **Client helpers:** `sendForm`, `getBlob` and `sendDelete` in the fetch client. The roadmap's shared names are updated.
  - **Page tests:** the tests that render the whole claim page now each answer the new documents request with an empty list.
- **A test hit the test-environment mismatch again, the other way round:** the download test's fake server built its reply from the test environment's `Blob`, which Node's `Response` can't read. It now replies with plain text. This was the test's fault, not the app's.
- **Result:** frontend 59 tests, as the plan predicted; build clean, lint with 0 warnings. Backend 147.
- **Checked against the real app:** done in Task 1 (entry 60) through the same frontend proxy the panel uses: upload, byte-identical download, Spring's own 10 MB limit, the wrong-type refusal, and delete.
- **Deviations from the plan:** the download test's reply body.
- **Time spent on slice 8:** about 16 min (16:18–16:34, from commit times).

---

## 2026-12-16: slice 9, README and wrap-up

### 62. Slice 9 plan
- **Asked:** commit Task 2 and write the slice 9 plan.
- **AI read before planning:**
  - the roadmap's slice 9 section ("Done when a fresh clone runs by following the README")
  - the current README
  - design.md sections 8 and 9
  - the ADR index
  - the seed data for the demo claims
- **AI found two things to fix or guard against:**
  - **The README's Node requirement is wrong:** "Node.js 20 or later", but Vite 8 needs 20.19+ or 22.12+.
  - **A clean-clone hazard:** Docker Compose names the project after its folder, and `compose.yaml` sets no name. A clone in a folder also called `claims-workbench` would take over the running database container and its data. The plan clones into a differently named folder, on database port 5441.
- **AI proposed:** 2 tasks and 7 decisions.
  - **Task 1, documentation:** README sections for what it does, a demo walkthrough, decisions, known gaps and next steps; design.md updates; a fact index for the Reflection.
  - **Task 2, verification:** a clean-clone run-through that follows the README literally and checks every number in the walkthrough against fresh data.
  - **Decisions include:**
    - the walkthrough following the brief's own flow
    - no new ADRs (decisions made while building are listed in the README instead)
    - two known gaps added: the over-limit reserve, and what is checked by hand
    - the order of the next steps
    - an AI-labelled fact index under the Reflection prompts, with the reflection itself left to me
- **Estimate:** 30 min (the roadmap had 15). The roadmap total is now about 6 h 35 min.
- **I decided:** started Task 1 without changing any of the 7 decisions.

### 63. README, design.md and journal wrap-up
- **Asked:** commit the plan and start Task 1.
- **AI did:**
  - **Checked design.md's API table against the contract:** the same 17 endpoints on both sides, so no fixes were needed.
  - **design.md:**
    - a note on how uploads are handled (type from contents, generated names)
    - two known-gap rows: the over-limit reserve (new), and end-to-end tests (now naming what is checked by hand)
    - an "Outcome" line in the build order: all nine slices built, nothing cut
  - **README, rewritten as planned:**
    - a "What it does" table with the depth of each area
    - the corrected Node requirement (20.19+ or 22.12+)
    - where uploads are stored
    - a six-step demo walkthrough with extras
    - test counts, and what is checked only by hand
    - decisions with links to every ADR, plus the five decided while building
    - known gaps, and the next steps in order

    All 19 files the README links to exist.
  - **Journal:**
    - Under three of the four Reflection prompts, a fact index of entry numbers, labelled as compiled by the AI. "What I would do differently" has none, and every `_…_` blank is left in place.
    - Added the missing slice headings for slices 6–9, which had run on under slice 5.
- **AI corrected its own index while compiling it:**
  - It first listed entry 07 (assessments) as an override. The entry shows it was a choice among the AI's three options. The "overrode" list is now split: changes to AI proposals, choices among AI options, calls on AI observations, and the decision against cutting documents.
  - It first claimed every task in slices 6–8 matched its predicted test count. Slice 6's frontend tasks didn't (entries 50 and 52), and the line now says so.
- **Not yet checked:** the walkthrough's numbers for the assessment and the suggested payment (steps 4–5). Task 2 checks them against fresh data.
- **Deviations from the plan:** the slice headings, and the split "overrode" list.

### 64. Clean-clone run-through
- **Asked:** commit Task 1 and start Task 2.
- **AI did:** followed the README word for word on a fresh copy of the committed repository (commit `6705dd5`).
  - **The copy:** cloned into a folder named `workbench-clean-clone`, so Docker treated it as its own project, with its database on port 5441 (the README's other-port instructions). My `claims-workbench` database kept running, untouched.
  - **My servers:** stopped for the run, and restarted afterwards.
  - **No `JAVA_HOME`:** the AI set none, as a reader following the README wouldn't. The `java` on the path is 25, so the README's steps work as written.
- **Results on the clean clone:**
  - **Backend:** `./mvnw verify` passed 147 tests.
  - **Frontend:** `npm install` reported 0 vulnerabilities. `npm test` passed 59, the build succeeded, and lint showed 0 warnings.
  - **The app:** it served `/claims` on fresh sample data: 25 claims, 3 messages, no documents.
- **The walkthrough, checked against fresh data:** every number and behaviour the README quotes held.
  - **Caseload:** MC-2026-0012 is in Ananya's default view, with ₹70,000 outstanding and 1 warning.
  - **Warnings:** ₹15,000 over the reserve, and the ₹5,000 excess. Exposure ₹70,000 / ₹4,95,000.
  - **Estimates:** ₹62,000 and ₹85,000. Approve is blocked with its reason.
  - **Assessment:** Accept, ₹85,000 approved, ₹80,000 reserve. Approve is then allowed, and the suggested payment is ₹80,000.
  - **Messaging:** a message was Delivered in 3 s, and the simulated reply's estimate went to the top of the list.
  - **Edit conflict on MC-2026-0013:** after Vikram's change, Ananya's stale change got 409, naming "Vikram Mehta" and the time.
  - **A revised estimate before a decision** (MC-2026-0009) raised "exceeds the reserve by ₹15,000".
  - **Documents:** the round trip came back byte-identical, and the delete left no files.
  - **The failing repairer:** the retried MC-2026-0014 message was Failed again after 5 attempts, at about 41 s.
  - **Search:** "iyer" finds MC-2026-0012.
- **README corrections needed:** none.
- **Teardown:** the clone's servers, container, volume, network and folder were all removed. `docker compose ls` shows only my original project.
- **Limits of this check:** Maven and npm downloads on this machine are shared, so the run proves the repository is complete, not that a machine with nothing cached would work. Ports 8080 and 5173 are fixed, so the clone needed my servers stopped.
- **Deviations from the plan:** none.
- **Time spent on slice 9:** about 11 min (16:34–16:45, from commit times).

---

## 2026-12-16: slice 10, UI polish

### 65. UI review: design and plan
- **Asked:** after using the app, I asked for these adjustments:
  - name the app ProtectYou
  - make the caseload's panel proper widgets
  - add a left side menu
  - asked whether the backend UP status is needed in the UI
  - pointed out that the Stage multiselect looks odd with every stage selected
- **AI did:**
  - Used its brainstorming process and offered browser mockups for the visual questions; I accepted. The mockups were kept in the session's scratch folder, not the repository.
  - Before drawing the widgets, read its data-visualisation guidance. Headline numbers should be stat tiles, not a chart, and status colours (red, green) must not be reused for stages.
- **Options shown, and what I decided:**
  - **Layout:** A, a slim header and a side menu of saved views (My caseload, All claims, Awaiting info, Ready to settle). The other options were a full-height dark sidebar, and a menu of recently opened claims.
  - **Widgets:** B, clickable stage tiles that filter the list, plus Outstanding and Potential money tiles. The other options were number tiles with a coloured stage bar, and two compact cards.
  - **Stage filter:** A, remove the Stage box, since the tiles became the stage filter. The other options were a compact "Stages: All ▾" checkbox button, and a pill box capped at "+5 more".
  - **Backend status:** shown only when the backend is down, as a red bar. The other options were removing it entirely, and moving a small badge to the bottom of the menu.
  - In each case I chose the option the AI recommended.
- **AI added one detail when recording the design, and said so:** a menu item stays highlighted while searching, sorting or paging within its view; only the owner and stages decide it.
- **Recorded:**
  - design.md section 3 "Layout" now describes the result.
  - The plan is `docs/plans/2026-12-16-slice-10-ui-polish.md`, in 2 tasks:
    1. Name, menu and banner.
    2. Stage tiles and money tiles.

    It's frontend only. The frontend goes from 59 tests to 63, and the estimate is 35 min.
  - The roadmap gains a slice 10 row, and its total of estimates is now about 7 h 10 min.
- **I decided:** started Task 1 with the plan as written.
- **Why (my reasoning):** The app should look like a product to a reviewer, not a prototype. I picked widgets that do a job (tiles that filter), a menu of views that need no backend work, and one stage control instead of two. The backend status belongs on screen only when something is wrong.

### 66. Name, side menu and backend-down banner
- **Asked:** commit the plan and start Task 1.
- **AI did:**
  - Wrote 6 tests first:
    - 3 for the menu: each link's address; the right item highlighted even with a search, sort and page in the URL; nothing highlighted on a claim page
    - 3 for the banner: nothing while the backend is up; a warning when it reports itself down; a warning when it can't be reached
  - Removed the old badge's 3 tests. The new ones failed because the menu and banner didn't exist yet.
  - **The app's name** is "ProtectYou", in the header and the browser tab title.
  - **The left menu** lists My caseload, All claims, Awaiting info and Ready to settle. It folds behind a menu button on narrow screens, and closes after a choice there.
  - **The "Backend UP" badge is gone.** A red "Can't reach the server" bar now appears above the page only while the health check fails.
  - **A small tidy-up:** the "same stages in any order" comparison the URL code already used is now one shared function, also used by the menu.
- **Result:** all new tests passed on the first run. Frontend 62 tests, as the plan predicted; build clean, lint with 0 warnings. The running app serves the new title, and the health check still answers through it.
- **Deviations from the plan:** none.

### 67. Stage tiles and money tiles
- **Asked:** commit Task 1 and start Task 2.
- **AI did:**
  - Replaced the old strip test with 2 tile tests, which failed because no stage tile buttons existed yet:
    - the tiles show each stage's count, and the money tiles show each currency on its own line
    - clicking a stage tile filters the list and marks the tile as pressed, and clicking it again goes back to every active stage
  - **Stage tiles:** seven, in lifecycle order, with Declined and Closed greyed and dashed. Each is a real button, announced as, for example, "Awaiting info, 3 claims", and shows whether it's pressed.
  - **Money tiles:** Outstanding and Potential, with INR large and every other currency on its own smaller line, never added together.
  - **Removed:** the Stage dropdown and the old strip. The README's wording now refers to the tiles and the side menu's views.
  - Stopped the mockup server; its files stay in the session's scratch folder, outside the repository.
- **Result:** both passed on the first run. Frontend 63 tests, as the plan predicted; build clean, lint with 0 warnings. Backend unchanged at 147.
- **Deviations from the plan:** none.
- **Time spent on slice 10:** about 22 min (16:45–17:07, from commit times).

---

## 2026-12-16: review against the rubric

### 68. Evaluation against the rubric, and the reflection
- **Asked:** evaluate the submission against the brief's rubric, then draft the Reflection.
- **AI did:**
  - Ran both test suites: backend 147 and frontend 63 passed, lint showed 0 warnings, and the build succeeded.
  - Rated each rubric dimension from the README, the journal, the ADRs and the code. It flagged:
    - the Reflection was still blank
    - 14 entries accept a recommendation unchanged
    - several decision entries have no reasoning
    - the total time wasn't stated anywhere
    - the README says the frontend has 59 tests; it has 63
  - Drafted the Reflection from the entries above.
- **I did:** gave the design session's length (45 min, which the commit times don't show) and rewrote the Reflection in my own words.
- **AI checked my rewrite against the journal and corrected:**
  - **Its own mistake:** its draft said the plans came to about 17,000 lines. That figure also counted the journal, design and ADRs; the plans alone are about 15,800.
  - **Scope (entry 01):** the AI suggested how deep to build each part, not how to split the work into slices.
  - **The journal (entry 28):** the AI didn't remind me; it said "review, journal, commit" at the end of each task, but only the commits happened.
  - **Smaller points:** which slices' test counts matched the plan, how the Retry mistake is described, and what the total time includes.
- **I added my reasoning** to entries 02, 03, 05, 06, 08, 09, 10, 12, 13 and 14, and pointed entry 11 to its ADR. The AI only fixed typos and tense, dropped the option letters (A, B) that only the design conversation used, and corrected one fact in entry 09: payments are part of the Assessments module, not a module of their own.
- **Also updated:**
  - the README's frontend test count (59 → 63)
  - a time-spent line in the README
  - the design time in entry 15

---

## Reflection: AI's effect on pace and quality

### Where AI saved the most time

The biggest time saving was during the actual build. The ten slices took around 3 hours and 35 minutes of commit time (13:33–17:07), which was roughly half of the 7 hours and 10 minutes estimated by AI across all ten slices. For example, slice 7 was estimated to take 75 minutes but was completed in 30.

AI helped most with the parts that would normally take me the longest: setting up Spring Boot and React, creating entities and controllers, and writing the 210 tests. Most of the tests passed the first time the code was run.

Another thing that helped was that it didn't always assume things would work. Before building on unfamiliar areas, it ran small experiments to check things like springdoc, Hibernate array mapping and how the test environment handled files (entries 27, 41, 59). This saved us from making plans based on assumptions that might have been wrong.

It also drafted the ADRs and the explanations for why we didn't choose certain alternatives. I could review and refine those rather than starting from scratch.

The design session took 45 minutes, so design and build together took around 4 hours and 20 minutes. That is within the 5-hour limit, although we still went over the original 2–3 hour target. Tidying the journal took 20 minutes (17:07–17:27). I wrote this reflection and my reasoning the next morning, which took about 15 minutes more.

Looking back at the journal, there were a few other things that made the process efficient:

- Every slice had a plan covering the code, tests and expected test counts.
- The predicted test counts were accurate for every task in slices 7 and 8, and for slice 6's backend tasks.
- We also checked important parts against the running application, including delivery, Retry, replies, revised estimates and file uploads (entries 55, 56, 58, 60).

### Where AI got things wrong and how we caught them

The journal records 16 mistakes made by AI. Of these, tests, lint and contract checks caught 10, AI's own reviews caught another 4, and I caught 2 myself.

This made one thing quite clear: the biggest safety net was the test-first approach, rather than relying on my ability to spot every issue by reading the code.

The two mistakes I caught myself were particularly important. In the first case, AI added six domain rules to the specification without discussing them with me (entry 15). These included rules around reserve release, payment caps and the payable formula. I reviewed them and decided to keep all six, but they should have been discussed before being added.

The second issue was with the journal (entry 28). AI ended every task saying "review, journal, commit", but only the commits happened, and the journal itself was falling behind. I had to catch this and make it clear that every task needed a corresponding journal entry.

One of the more time-consuming mistakes was planning around the latest package versions without checking whether they would actually work in our environment (entries 32 and 34). This caused an installation issue and delayed a task because the generator had to be run separately. After that, AI started checking package versions and APIs before making plans, and the same problem did not happen again.

Other issues were generally caught by tests, lint or AI's own reviews. These included incorrect test assumptions (entries 26, 52), a missing contract regeneration step (48), a TypeScript narrowing problem (53), an incorrect failure-code prediction (38) and a Retry case the plan had missed (55).

### Where I overrode AI and whether those decisions were right

I directly changed AI's suggestions three times: the initial scope, the currency choice and the way we maintained the journal (entries 01, 04, 28).

Looking back, I think these were the right decisions.

- **Scope:** I provided my own list of capabilities and the end-to-end workflow, while keeping AI's suggestion for how deep to build each part: the motor workflow in full, caseload and documents at a basic level. This worked well, and we managed to build all ten slices without cutting any functionality.
- **Currency:** Choosing INR with Indian digit grouping made more sense for the intended users, who would be working with rupees regularly. Keeping totals separate by currency also avoided adding amounts in rupees and dirhams together.
- **Journal:** I caught that the journal was falling behind and changed the approach to require an entry for every task. This made it much easier to track what had actually happened.

There were also a few other decisions where I agreed with AI's recommendations after considering them.

For example, limiting suggested payments to cases that were in the Approved state was the right choice (entry 46). It reduced the possibility of making a second or incorrect payment.

I also decided to build the documents feature even though it went against the original cut rule (entry 59). It was estimated at 35 minutes but actually took only 16, so I think keeping it was worth it.

One decision I would still like to reconsider is the choice not to show a warning when a reserve goes over the limit (entry 52). I'm not completely convinced that leaving this out was the right call, especially if users need to spot potential issues early.

Another decision I might question is sharing the selected adjuster across browser tabs using localStorage (entry 36). Although it worked for the demo, it meant that demonstrating two adjusters required using a private window. I would probably look for a cleaner approach next time.

### What I would do differently next time

There are a few things I would change if I were doing this project again.

- **Be stricter about the scope.** The original target was 2–3 hours, but the design session resulted in a scope that AI estimated would take around 4–5 hours. As the work progressed, the estimates kept growing. We had agreed on what could be cut, but I never enforced a hard stopping point. Next time, I would decide what absolutely needs to be built and stick to that limit.
- **Keep the plans shorter.** The detailed plans came to around 15,800 lines, much of it code. They helped speed up development, but there was more than I could realistically review properly. Next time, I would prefer smaller, task-level plans and spend more time reviewing the actual changes.
- **Challenge recommendations before accepting them.** I tended to accept most of AI's suggestions unless I had a strong reason not to. Next time, I would ask it to explain the drawbacks and alternatives as well, so that I am making a conscious decision rather than simply going with the first recommendation.
- **Record my reasoning as I go.** Most of the explanations about why I made certain decisions were added after the build was finished. It would have been much more useful to write them down at the time, while the context was still fresh.
- **Test the complete demo flow earlier.** I checked the end-to-end flow manually towards the end. Next time, I would write at least one browser test for the main demo journey much earlier, so that integration issues are picked up before the final stage.

Overall, AI made a significant difference to how quickly I could build the application. But the experience also showed me that speed alone isn't enough. The quality came from combining AI's ability to generate and implement quickly with my own part in it: setting the scope, changing the currency, catching the six rules it added without asking, and keeping the journal current. I would use the same approach again, but with tighter scope control and more deliberate reviews.
