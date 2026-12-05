import '@testing-library/jest-dom/vitest'
import { cleanup, configure } from '@testing-library/react'
import { afterAll, afterEach, beforeAll } from 'vitest'

import { compareTray } from '@/features/explore/compareStore'

import { server } from './server'

// The full suite runs files in parallel, and pages are lazy routes: the first visit to a page in a
// test imports (and transforms) its module, which can take seconds under load. findBy*/waitFor get
// 10 s; the per-test timeout (vite.config.ts) is 15 s.
configure({ asyncUtilTimeout: 10_000 })

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
afterEach(() => {
  server.resetHandlers()
  cleanup()
  document.cookie.split(';').forEach((cookie) => {
    const name = cookie.split('=')[0]?.trim()
    if (name) document.cookie = `${name}=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/`
  })
  localStorage.clear()
  compareTray.reset()
})
afterAll(() => server.close())
