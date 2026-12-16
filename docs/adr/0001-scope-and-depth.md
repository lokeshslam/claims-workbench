# 0001. One end-to-end motor workflow, with depth set per part

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

The brief lists eight adjuster capabilities and a time budget of 2–3 hours, with a 5-hour cap. Built to equal depth, each capability would get about 20 minutes and all would be shallow. The brief says the most important thing is a coherent end-to-end workflow, and gives an example: open a motor claim → review incident → check coverage → review repair estimate → update status → record assessment → message the repairer.

## Decision

Build that workflow, and liability exposure, to full depth. Give the caseload (workload, search, filter, sort) and documents basic depth. Build the motor flow only; property exists as a claim type with no screens of its own.

## Alternatives considered

- **Equal depth for all eight capabilities.** Gives broad coverage, but nothing would be convincing in a demo or under questioning.
- **One capability only (for example, just the caseload).** Deep, but it doesn't show the end-to-end flow the brief asks for.

## Consequences

- The walkthrough demo follows a single story.
- Documents and property claims are visibly thinner, and the README says so.
- The build order puts the least important parts last, so running out of time cuts the least valuable work.
