# AI Working Journal

A running log of how I used AI on this project: what I asked, what it proposed, what I decided, and where I overrode or corrected it.

- **Tool:** Claude Code (Claude Opus 5.5)
- **Way of working:** for each decision, Claude proposes 2–3 options with trade-offs and a recommendation, and I choose. For each build slice, Claude implements, I review the changes, and I commit.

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
- **Why (my reasoning):** _…_

### 02. What "check policy coverage" means
- **AI proposed:** show only / show plus warnings / automatic decision. It recommended warnings.
- **I decided:** show plus warnings; the adjuster decides ([ADR 0002](docs/adr/0002-coverage-warnings.md)).
- **Why (my reasoning):** _…_

### 03. Defining "potential" liability
- **AI proposed:** worst case under the policy / gap to the latest estimate / both. It recommended worst case as the figure and the estimate gap as a warning.
- **I decided:** as recommended ([ADR 0003](docs/adr/0003-liability-exposure.md)).
- **Why (my reasoning):** _…_

### 04. Currency
- **AI proposed:** totals grouped per currency, never added together. Its examples used euros.
- **I decided:** the currency should be INR. When asked whether INR is the only currency or the main one: **INR as the main currency, others still exist**, with **Indian digit grouping** ([ADR 0004](docs/adr/0004-currency.md)).
- **Overrides / corrections:** changed the AI's default currency to INR and added Indian digit grouping.
- **Why (my reasoning):** _…_

### 05. Repairer communication
- **AI proposed:** log only / background sending with simulated replies / plus a separate repairer screen.
- **I decided:** background sending with simulated replies ([ADR 0007](docs/adr/0007-repairer-messaging.md)).
- **Why (my reasoning):** _…_

### 06. Claim lifecycle
- **AI proposed:** Open → Under review ⇄ Awaiting info → Approved or Declined → Settled → Closed, with reopen, plus rules for Approved, Declined and reopen.
- **I decided:** accepted as proposed ([ADR 0005](docs/adr/0005-claim-lifecycle.md)).
- **Why (my reasoning):** _…_

### 07. Assessments
- **AI proposed:** free-text note / structured assessment / structured plus authority limits.
- **I decided:** structured, **without** authority limits ([ADR 0006](docs/adr/0006-structured-assessments.md)).
- **Why (my reasoning):** _…_

### 08. Who is the adjuster
- **AI proposed:** one built-in adjuster / adjuster picker / real sign-in.
- **I decided:** adjuster picker ([ADR 0008](docs/adr/0008-adjuster-picker.md)).
- **Why (my reasoning):** _…_

### 09. One service or several
- **AI proposed:** one service split into modules / several services / one unstructured service.
- **I decided:** one service split into modules ([ADR 0009](docs/adr/0009-one-service-with-modules.md)).
- **Why (my reasoning):** _…_

### 10. Backend
- **I decided:** Spring Boot over .NET ([ADR 0010](docs/adr/0010-spring-boot.md)).
- **Why (my reasoning):** _…_

### 11. Database
- **I decided:** PostgreSQL in Docker, and I asked for the justification to be written down. Claude drafted it, plus answers to likely "why not X?" questions ([ADR 0011](docs/adr/0011-postgresql.md)).
- **Why (my reasoning):** _…_

### 12. Frontend
- **AI proposed:** React + TanStack Query / Angular / server-rendered pages.
- **I decided:** React + TanStack Query ([ADR 0012](docs/adr/0012-react-tanstack-query.md)).
- **Why (my reasoning):** _…_

### 13. API contract
- **AI proposed:** contract first / code first with a committed contract file / no formal contract. It recommended against contract first because Java code generators may lag Spring Boot 4.2.
- **I decided:** code first with a committed contract file ([ADR 0013](docs/adr/0013-api-contract.md)).
- **Why (my reasoning):** _…_

### 14. UI components
- **AI proposed:** plain CSS / Mantine / MUI.
- **I decided:** Mantine ([ADR 0014](docs/adr/0014-mantine.md)).
- **Why (my reasoning):** _…_

### 15. Design review
- **AI did:** presented the design in five sections (architecture, data model, API, screens, testing and build order). I approved each one.
- **Changes the AI made to its own design during review:**
  - **Section 2:** dropped the separate queue table it had proposed in section 1. The message row is enough.
  - **Section 4:** changed "allowed stages" from a plain list to `{to, allowed, blockedReason}`, so the UI can explain disabled buttons.
- **I checked:** that `Idempotency-Key` was in the design to stop duplicate messages. It was (section 3). Claude explained why stage changes and assessments don't need it: the version check already rejects a duplicate.
- **AI estimate:** 4–5 hours for the whole design, over the 2–3 hour target. Agreed to cut from the bottom of the build order if needed.
- **Rules the AI added while writing the spec, never discussed** (to review):
  - The reserve is released when a claim is Declined or Closed.
  - A payment can't exceed outstanding.
  - Payable amount = approved × liability % − excess.
  - Only Warning-severity warnings need acknowledging.
  - Default caseload sort is longest-waiting first.
  - An unknown adjuster gets 401.
- **Why (my reasoning):** _…_
- **Time spent:** _…_
