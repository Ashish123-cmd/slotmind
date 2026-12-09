import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterAll, afterEach, beforeAll, vi } from 'vitest'
import { server } from './test/server'

const originalFetch = globalThis.fetch

beforeAll(() => {
  globalThis.fetch = ((input: RequestInfo | URL, init?: RequestInit) => {
    if (typeof input === 'string') {
      return originalFetch(new URL(input, window.location.origin), init)
    }
    return originalFetch(input, init)
  }) as typeof fetch
  server.listen()
})

afterEach(() => {
  cleanup()
  server.resetHandlers()
  vi.useRealTimers()
})

afterAll(() => {
  server.close()
  globalThis.fetch = originalFetch
})
