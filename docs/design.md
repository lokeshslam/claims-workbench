# Claims Workbench: Design

- **Status:** Approved section by section on 2026-12-16
- **Decision records:** [docs/adr](adr/)

## 1. Goal and scope

ProtectYou Insurance adjusters handle motor and property claims across six markets using legacy screens, spreadsheets and email. The Claims Workbench gives them one place to work a claim from first review to settlement.

### What an adjuster can do

1. View their assigned claims and overall workload.
2. Search, filter and sort claims.
3. Open a claim and review its details.
4. View claimant, policy, incident and financial information.
5. Update claim status and record decisions.
6. Upload and manage supporting documents.
7. Communicate with partner repairers.
8. Track outstanding and potential liability exposure.

### The workflow the build is judged on

> An adjuster opens a motor claim → reviews the incident → checks policy coverage → reviews the estimated repair cost → updates the claim status → records an assessment → communicates with the repairer.

Every part of the design serves this flow. Eight capabilities can't all be built to full depth in the time available, so depth is set per part ([ADR 0001](adr/0001-scope-and-depth.md)):

| Part | Depth | Scope |
|---|---|---|
| The workflow above | Full | Real data, validation, business rules, tests |
| Liability exposure | Full | Outstanding, potential, and the estimate-gap warning |
| Caseload: workload, search, filter, sort | Basic | One list. Filter by status, type and assignee; sort by age, outstanding, potential or incident date; search by claim number or claimant name |
| Documents | Basic | Upload, list, download and delete, stored on local disk |
| Motor vs property | Motor flow only | Property is a claim type in the data, with no property-specific screens |

## 2. Domain rules

### 2.1 Coverage warnings

The system shows the policy and raises warnings. **The adjuster makes the coverage decision** ([ADR 0002](adr/0002-coverage-warnings.md)). Warnings are calculated each time a claim is read and are never stored.

| Code | Severity | Raised when |
|---|---|---|
| `POLICY_NOT_ACTIVE` | Warning | Policy status is Cancelled or Lapsed |
| `INCIDENT_OUTSIDE_POLICY_PERIOD` | Warning | Incident date is before the policy start date or after its end date. Both dates are inside the period |
| `LOSS_NOT_COVERED` | Warning | The policy's cover type does not include the claim's loss type (see the table below) |
| `ESTIMATE_EXCEEDS_LIMIT` | Warning | Latest repair estimate is above the policy limit |
| `ESTIMATE_EXCEEDS_RESERVE` | Warning | Latest repair estimate is above the current reserve (the estimate gap; see 2.2) |
| `EXCESS_APPLIES` | Info | The policy has an excess above zero |

Which loss types each cover type includes:

| Cover type | Covers |
|---|---|
| Comprehensive | Own damage, Third party, Theft |
| Third-party only | Third party |
| Property standard | Fire, Water damage |

### 2.2 Liability exposure

Defined in [ADR 0003](adr/0003-liability-exposure.md):

- **Paid:** the sum of payments.
- **Outstanding = reserve − paid.** The money still expected to be paid.
- **Potential = max(0, policy limit − excess − paid).** The worst case under the policy.
- **Estimate gap:** when the latest repair estimate is above the reserve, the `ESTIMATE_EXCEEDS_RESERVE` warning shows the difference.
- **Declined and Closed claims:** when a claim moves to Declined or Closed, its remaining reserve is released (reserve becomes equal to paid). Outstanding and potential then show as zero.

### 2.3 Currency and number formatting

Defined in [ADR 0004](adr/0004-currency.md):

- **Currencies:** INR is the main currency. Four markets use INR (India North, South, East and West); Singapore uses SGD and the UAE uses AED.
- **Claim currency:** every amount is stored as an exact decimal (`numeric(14,2)`) with a currency code. All amounts on a claim are in the claim's currency.
- **Money type:** a `Money` type refuses to add or compare amounts in different currencies.
- **Totals:** caseload totals are grouped by currency, INR first, and **never added across currencies**.
- **Formatting:** the UI formats all amounts and dates with the `en-IN` locale, which gives Indian digit grouping (₹1,20,000).

### 2.4 Claim lifecycle

Defined in [ADR 0005](adr/0005-claim-lifecycle.md):

```
OPEN ──► UNDER_REVIEW ◄──► AWAITING_INFO
              │
      ┌───────┴────────┐
      ▼                ▼
  APPROVED          DECLINED
      │                │
      ▼                │
  SETTLED              │
      │                │
      └──► CLOSED ◄────┘
             │
             └──► (reopen) UNDER_REVIEW
```

| From | To | Rule |
|---|---|---|
| Open | Under review | None |
| Under review | Awaiting info | None |
| Awaiting info | Under review | None |
| Under review | Approved | A current assessment exists with liability Accept or Partial, and the reserve is above zero |
| Under review | Declined | Reason required. The reserve is released |
| Approved | Settled | A payment is recorded: above zero and no more than outstanding |
| Settled | Closed | The reserve is released |
| Declined | Closed | None |
| Closed | Under review | Reopen. Reason required |

- **Server-side enforcement:** the server enforces every rule.
- **Allowed stages:** the claim response lists each possible next stage as `{to, allowed, blockedReason}`, so the UI can show a disabled button with its reason ("Record an assessment first").
- **History:** every move writes a `status_history` row.

### 2.5 Assessments

Defined in [ADR 0006](adr/0006-structured-assessments.md). An assessment records the adjuster's decision.

| Field | Rule |
|---|---|
| Liability | Accept, Partial or Decline |
| Liability percent | Required for Partial (1–99). Accept counts as 100, Decline as 0 |
| Approved amount | The agreed repair cost, zero or more. Pre-filled with the latest estimate |
| New reserve | At least the amount already paid |
| Reserve reason | Required when the new reserve differs from the current one |
| Acknowledged warnings | Must list the code of every warning of severity Warning showing on the claim |
| Notes | Free text, optional |

- **Never edited:** assessments are append-only. The newest one is the current one.
- **When allowed:** only while the claim is Under review or Awaiting info.
- **What it writes:** the assessment and the claim's new reserve are saved in one transaction.
- **Payment default on Settle:** the payable amount is approved amount × liability percent − excess. It is never below zero and is capped at outstanding.
- **Authority limits:** out of scope; see section 8.

## 3. Architecture

Defined in ADRs [0009](adr/0009-one-service-with-modules.md), [0010](adr/0010-spring-boot.md), [0011](adr/0011-postgresql.md), [0012](adr/0012-react-tanstack-query.md) and [0014](adr/0014-mantine.md).

```
Browser: React + Mantine + TanStack Query
  │  JSON over /api/v1/...   (header X-Adjuster-Id from the "Working as" picker)
  ▼
Spring Boot: one service, five modules
  ├─ claims       claim, lifecycle rules, caseload queries, status history
  ├─ policies     policy, cover type, limits, excess, coverage warnings
  ├─ assessments  assessments, reserves, payments, exposure
  ├─ documents    upload, list, download, delete (files on local disk)
  ├─ messaging    repairer messages, background sender, inbound replies
  │                 └─ RepairerGateway (interface) → FakeRepairerGateway
  └─ shared       Money, error responses, current adjuster
  ▼
PostgreSQL 18 in Docker: schema via Flyway migrations
```

- **Packages:** `com.protectyou.workbench.<module>`.
- **Table ownership:** each module owns its tables. Other modules call its public service class, never its repositories.
- **One exception, for read-only lists:** the caseload and workload queries (`CaseloadQuery`) join `claim`, `policy`, `adjuster` and `repair_estimate` directly, because sorting and totalling by exposure across all claims needs a single query. They never write. Their outstanding and potential expressions mirror `Exposure`; a test compares both on every sample claim.
- **Coordination:** the claims module coordinates stage changes. It asks assessments for the current assessment and policies for the warnings.
- **Adjusters (no real login):** the frontend sends `X-Adjuster-Id` with every request once an adjuster is chosen. Endpoints that act as an adjuster require it, and a missing or unknown id gets 401 `UNKNOWN_ADJUSTER` ([ADR 0008](adr/0008-adjuster-picker.md)). `GET /adjusters` does not, because the picker needs it before anyone is chosen. Any adjuster can act on any claim; access control is a known gap.

### Frontend

- **Routes** (React Router):
  - `/claims` is the caseload. Filters, sort and page live in the URL.
  - `/claims/:id` is the claim page.
- **Folders:** `src/api` (generated types, fetch client), `src/features/caseload`, `src/features/claim`, `src/shared`.
- **Layout** (UI review after slice 9):
  - The header shows the app's name, **ProtectYou**, and the "Working as" picker.
  - A left menu lists saved views of the caseload: My caseload, All claims, Awaiting info, Ready to settle. A view is highlighted when the list shows its owner (Mine or All) and stages; search, type, sort and page don't change the highlight. On narrow screens the menu folds behind a menu button.
  - **Caseload widgets:** one tile per stage with its count, with Declined and Closed greyed. Clicking a tile filters the list to that stage, and clicking it again returns to every active stage; this replaces the stage dropdown. Two money tiles, Outstanding and Potential, show a line per currency, never added together. Like the old strip, the tiles count the whole caseload (Mine or All) and ignore type and search.
  - **Backend status:** there is no permanent badge. A red bar appears only while the health check fails, and goes away once the backend answers.
- **Where state lives:**
  - Server data lives only in TanStack Query.
  - Filters and sort live in the URL.
  - Form input lives in component state.
  - The chosen adjuster is kept in `localStorage`.

How fresh each kind of data is kept:

| Data | Rule |
|---|---|
| Adjusters list | Fetched once per session |
| Caseload and workload | Refetched when the tab regains focus. "Updated N s ago" is shown |
| Claim page | Refetched when the tab regains focus. Refetched after any change to that claim |
| Messages | Refetched every 3 s while any message is Sending; this stops when none are |

## 4. Data model

```
adjuster ──< claim >── policy          repairer
              │  (incident fields live on the claim row)
              ├──< repair_estimate >── repairer
              ├──< assessment        (append-only)
              ├──< payment
              ├──< status_history
              ├──< document
              └──< repairer_message
```

| Table | Columns (main ones) |
|---|---|
| `adjuster` | id, name |
| `repairer` | id, name, city |
| `policy` | id, number, holder name, vehicle registration, cover type, start date, end date, status, limit, excess, currency |
| `claim` | id, number, type, status, market, currency, policy id, assigned adjuster id, repairer id, claimant name, claimant phone, claimant email, incident date, incident location, loss type, incident description, reported at, **reserve**, **paid**, **version**, updated by, updated at |
| `repair_estimate` | id, claim id, repairer id, amount, description, received at |
| `assessment` | id, claim id, liability, liability percent, approved amount, reserve amount, reserve reason, acknowledged warnings, notes, created by, created at |
| `payment` | id, claim id, amount, payee, paid at, created by |
| `status_history` | id, claim id, from status, to status, reason, changed by, changed at |
| `document` | id, claim id, file name, content type, size, category, storage path, uploaded by, uploaded at |
| `repairer_message` | id, claim id, repairer id, direction, body, delivery status, attempts, next attempt at, last error, idempotency key, created by, created at, delivered at |

Design choices:

- **Reserve and paid are copied onto `claim`.** Each is updated in the same transaction as the assessment or payment that changes it, so caseload sorting and totals are simple queries. `assessment` and `payment` hold the full history.
- **`repairer_message` is its own delivery queue.** Its status and next-attempt columns drive the background sender, so no separate outbox table is needed.
- **`claim.version`** is a JPA `@Version` column used to detect conflicting edits ([ADR 0015](adr/0015-edit-conflicts.md)). Stage changes, assessments and payments increase it. Messages and documents don't touch it.
- **Unique `(claim_id, idempotency_key)`** on `repairer_message` stops duplicate sends.

## 5. API

All endpoints are under `/api/v1`. Every endpoint except `GET /adjusters` requires `X-Adjuster-Id`. The contract is generated from the code and committed to `contract/openapi.json` ([ADR 0013](adr/0013-api-contract.md)).

### Caseload

| Endpoint | Returns |
|---|---|
| `GET /adjusters` | Adjusters, for the picker |
| `GET /claims?assignedTo=me\|all&status=…&type=…&q=…&sort=<field>,<asc\|desc>&page=0&size=20` | A page of claim summaries: id, number, claimant name, type, status, incident date, age in days, assigned adjuster, outstanding and potential (each with its currency), warning count (Warnings only). Sort fields: `age`, `outstanding`, `potential`, `incidentDate`. Default: `age,desc` (longest-waiting first) |
| `GET /claims/workload?assignedTo=me\|all` | Claim count per status, and outstanding and potential totals per currency |

### Claim

| Endpoint | Request | Returns |
|---|---|---|
| `GET /claims/{id}` | | Claim, incident, claimant, policy summary, money (reserve, paid, outstanding, potential, latest estimate, payable: the suggested settlement, only while Approved), warnings, allowed stages, version |
| `GET /claims/{id}/history` | | Status changes, newest first. Assessments have their own panel (slice 5) |
| `GET /claims/{id}/estimates` | | Repair estimates, newest first |
| `POST /claims/{id}/transitions` | `{to, reason?, payment?: {amount, payee}, version}` | The updated claim |
| `POST /claims/{id}/assessments` | `{liability, liabilityPercent?, approvedAmount, reserveAmount, reserveReason?, acknowledgedWarnings, notes?, version}` | 201 with the updated claim |
| `GET /claims/{id}/assessments` | | Assessments, newest (current) first |

### Documents

| Endpoint | Notes |
|---|---|
| `GET /claims/{id}/documents` | List |
| `POST /claims/{id}/documents` | Multipart: `file`, `category`. PDF, JPEG or PNG, up to 10 MB |
| `GET /documents/{id}/content` | Download |
| `DELETE /documents/{id}` | Deletes the record and the file |
| (all uploads) | The type is recognised from the file's first bytes, not its name; files are stored under generated names, so an uploaded name never becomes part of a path |

### Repairer messages

| Endpoint | Notes |
|---|---|
| `GET /claims/{id}/messages` | Thread, oldest first |
| `POST /claims/{id}/messages` | `{body}` with an `Idempotency-Key` header. Returns **202** with the message in status Sending |
| `POST /messages/{id}/retry` | Re-queues a Failed message (attempts reset) |
| `POST /integrations/repairers/{repairerId}/messages` | Inbound, called by the repairer's system: `{claimNumber, body, revisedEstimate?}`. The claim must be assigned to that repairer. A revised estimate is saved as a new `repair_estimate` |

### Errors

Every error is an RFC 9457 problem details body with an extra `code` field.

| Status | Codes |
|---|---|
| 400 | `VALIDATION_FAILED` (with an `errors` list of field and message) |
| 401 | `UNKNOWN_ADJUSTER` |
| 404 | `NOT_FOUND` |
| 409 | `STALE_VERSION` (includes the current version, who changed the claim, and when) |
| 413 | `FILE_TOO_LARGE` |
| 415 | `UNSUPPORTED_FILE_TYPE` |
| 422 | `TRANSITION_NOT_ALLOWED`, `WRONG_STAGE`, `ASSESSMENT_REQUIRED`, `REASON_REQUIRED`, `WARNINGS_NOT_ACKNOWLEDGED`, `PAYMENT_EXCEEDS_OUTSTANDING`, `CURRENCY_MISMATCH`, `IDEMPOTENCY_KEY_REUSED`, `NO_REPAIRER`, `MESSAGE_NOT_FAILED`, `WRONG_REPAIRER` |

## 6. Failure handling

| Risk | Handling |
|---|---|
| Partial writes | Each command (stage change, assessment, payment, message send) runs in one database transaction |
| Stale data, two adjusters editing one claim | Commands send `version`. A mismatch returns 409 `STALE_VERSION`, and the UI offers a reload while keeping the form input ([ADR 0015](adr/0015-edit-conflicts.md)) |
| Double-click or network retry when sending a message | `Idempotency-Key`: one key per message draft, reused on retry. A repeat returns the original message; the same key with a different body returns 422. Two simultaneous repeats are caught by the unique constraint |
| Double-submit of a stage change or assessment | The `version` check: the second request is stale and gets 409 |
| Double upload | The upload button is disabled while an upload runs. The server does not deduplicate (known gap) |
| Slow or failing repairer system | Sending runs in the background (see below). The adjuster never waits on the repairer |
| Slow responses in the UI | Each panel has its own loading and error state. A failed panel doesn't break the page; it offers Retry |

**Background message sending** ([ADR 0007](adr/0007-repairer-messaging.md)):

1. A scheduled job runs every 2 s and selects up to 10 messages with status Sending whose next attempt is due. It uses `FOR UPDATE SKIP LOCKED`, so two app instances never pick the same message.
2. It calls `RepairerGateway.send` with a 3 s timeout.
3. On success the message becomes Delivered. On failure, attempts increase and the next attempt is pushed back 2, 4, 8 and then 16 s. After 5 failed attempts the message becomes Failed, with the last error stored.
4. `FakeRepairerGateway` waits 0.5–1.5 s on each call and always fails for one configured repairer, so failure and Retry can be shown live.

## 7. Testing

| Level | Covers |
|---|---|
| Unit (most tests) | Every allowed and blocked stage move; each coverage warning, including date edges; exposure maths, never below zero; `Money` refusing mixed currencies; payable-amount calculation; retry schedule |
| Integration (Spring Boot + Postgres via Testcontainers) | Caseload filter, sort and per-currency totals; stage change success, 409 stale and 422 missing assessment; assessment updating the reserve atomically; message sent, then delivered in the background; failure, retries, then Failed; idempotent resend; inbound reply with a revised estimate raising the estimate-gap warning; upload type and size limits; contract snapshot |
| Frontend (Vitest + Testing Library, API faked with MSW) | Filters written to the URL; blocked action showing its reason; conflict dialog keeping form input; message status checks stopping once delivered |
| End-to-end | None (known gap) |

### Sample data

Loaded by a Flyway migration in a separate location that only the `local` profile enables:

- **People:** 3 adjusters and 6 repairers, all fictional.
- **Claims:** about 25, across the six markets.
- **Coverage of cases:** every stage and every warning appears at least once.
- **Demo claim:** one Under review motor claim prepared for the workflow above.
- **Failing repairer:** one repairer configured to always fail delivery.

## 8. Known gaps

| Gap | Why it's out | What production needs |
|---|---|---|
| Real sign-in and access control | Time; the picker shows the same behaviour | Company identity provider (OIDC), with roles and claim-level access |
| Authority limits | Needs a second role and an approval queue | Per-adjuster payment and reserve limits, with supervisor approval |
| Property claim screens | Motor flow first | Property-specific incident and loss details |
| Document storage | Basic depth | Object storage, virus scanning, retention rules, upload deduplication |
| Real repairer integration | No partner system exists | Partner API, signed inbound callbacks, delivery receipts |
| Duplicate delivery after a timeout | A delivery that timed out may still have arrived, and the retry sends it again (at least once) | The repairer's system ignores a message id it has already received (the id goes with every delivery) |
| Reserve above what the policy can pay | Seen on MC-2026-0010 (reserve at the full limit, ignoring the excess); left as is (JOURNAL.md entry 52) | A warning when the reserve exceeds the limit less excess and payments |
| Currency conversion | Totals are per currency on purpose | Exchange-rate source and reporting in a base currency |
| End-to-end tests | Time | Browser tests of the demo flow. Checked by hand today: the background sender's 2-second schedule, a browser's real file upload, and the flow itself |

## 9. Build order

Each slice is a working, committed step:

1. Project skeleton: Compose, Spring Boot, React + Mantine, health check
2. Schema, sample data, `Money`
3. Claim page read-only (claim, warnings, exposure), plus the contract snapshot and generated types
4. Stage changes, edit conflicts, conflict dialog
5. Assessments
6. Caseload, workload strip, filters
7. Repairer messaging: send, background delivery, retry, inbound replies
8. Documents
9. README: decisions, gaps, next steps

**Estimate:** 4–5 hours for everything, inside the 5-hour cap. If time runs short, cut from the bottom: documents first, then inbound replies. Whatever is cut moves to section 8 with the reason.

**Outcome:** all nine slices were built and nothing was cut. Estimates were revised slice by slice in each plan ([roadmap](plans/2026-12-16-roadmap.md)); the actual time per slice is in [JOURNAL.md](../JOURNAL.md).
