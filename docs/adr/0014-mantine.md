# 0014. Mantine for UI components

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

The screens are dense: a claims table with filters, a claim page with panels, forms for the assessment and messages, and confirmation dialogs for stage changes. Building these accessibly by hand would take time meant for the workflow.

## Decision

Mantine, for its tables, form inputs with error display, modals, notifications, badges and layout. Its default look suits an internal tool.

## Alternatives considered

- **Plain CSS.** No dependencies and full control, but tables, forms, dialogs and keyboard accessibility would all be built by hand.
- **MUI (Material UI).** Very common in enterprise teams and complete. Heavier, and its Material look takes more work to make dense screens look right.

## Consequences

- One more runtime dependency.
- Accessible focus handling in dialogs and form error display come built in.
