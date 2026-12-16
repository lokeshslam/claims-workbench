# 0012. React single-page app with TanStack Query for server data

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

The adjuster's main screen is one claim with several panels:

- **Changes on its own:** message status moves from Sending to Delivered.
- **Changes after an action:** warnings and totals are recalculated after an assessment.
- **Can be stale:** another adjuster may have changed the claim.

The frontend's main job is keeping server data fresh and handling failed saves. The rubric asks for the state management approach to be reasoned explicitly.

## Decision

React 19 with TypeScript and Vite, with React Router for two routes.

State lives in four places:

- **Server data lives only in TanStack Query.** It handles caching, refetching when the tab regains focus, retries, cancelling requests, refetching after saves, and checking every 3 s while a message is Sending.
- **Screen state that should survive a reload or be shareable lives in the URL:** caseload filters, sort and page.
- **Form input** lives in component state.
- **The chosen adjuster** lives in `localStorage`.

There is no global state library.

## Alternatives considered

- **Angular.** Routing, forms and HTTP are all built in, and it is common in enterprise teams. More setup and code than the time allows.
- **Server-rendered pages (Spring templates + HTMX).** One app to run, with little JavaScript. Live status updates and the conflict dialog are possible but awkward, and there is less to say about state.
- **Redux or Zustand for all state.** Most state here is server data. A general store would duplicate what TanStack Query already handles.

## Consequences

- Two processes in development (Spring Boot and Vite). The Vite server forwards API calls to Spring Boot, so the browser sees one origin and the backend needs no CORS setup.
- Each piece of state has one obvious home.
