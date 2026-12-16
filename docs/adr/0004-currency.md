# 0004. INR as main currency, totals grouped per currency, Indian digit grouping

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

ProtectYou operates in six markets. The workbench's users work in INR, but the brief's "six markets" implies some claims are in other currencies. Adding amounts in different currencies gives totals that look right and are wrong.

## Decision

- **Main currency:** INR. Four markets (India North, South, East, West) use INR. Singapore (SGD) and the UAE (AED) are included so the multi-currency rules can be seen.
- **Storage:** every amount is stored as an exact decimal with its currency code. All amounts on a claim use the claim's currency.
- **Money type:** `Money` refuses arithmetic or comparison across currencies.
- **Totals:** caseload totals are grouped by currency, INR first, and never added across currencies.
- **Formatting:** amounts and dates use the `en-IN` locale (₹1,20,000).

## Alternatives considered

- **INR only.** Simplest, but it needs a stated assumption that all six markets are in India, and the panel may challenge that.
- **Convert to INR for one grand total.** Needs exchange rates, a rate source and a rate date. Out of scope.

## Consequences

- The sample data includes non-INR claims, so the per-currency totals are visible in the demo.
- A combined total in one currency is a known gap, listed with what it would need.
