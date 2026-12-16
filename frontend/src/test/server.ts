import { setupServer } from 'msw/node'

/** Fake backend for component tests. Each test registers the responses it needs with server.use(...). */
export const server = setupServer()
