import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'

import type { Me } from '@/api/types'

import {
  discoveryOptions,
  emptyPage,
  exploreOptions,
  libraryOptions,
  profileOptions,
  roadmapOptions,
} from './fixtures'

export const testUser: Me = {
  id: '00000000-0000-0000-0000-000000000001',
  email: 'ada@example.com',
  displayName: 'Ada Lovelace',
  onboardingCompleted: true,
  emailVerified: true,
}

export function problem(status: number, code: string, detail: string, extra: object = {}) {
  return HttpResponse.json(
    { type: 'about:blank', title: 'Error', status, detail, code, ...extra },
    { status, headers: { 'Content-Type': 'application/problem+json' } },
  )
}

/** Signs `user` in for the current test. */
export function signIn(user: Me = testUser) {
  server.use(http.get('/api/v1/me', () => HttpResponse.json(user)))
}

/**
 * Default handlers: CSRF bootstrap works, nobody is signed in, no profile exists yet.
 * Tests override as needed.
 */
export const handlers = [
  http.get('/api/v1/auth/csrf', () => {
    document.cookie = 'XSRF-TOKEN=test-csrf-token; path=/'
    return new HttpResponse(null, { status: 204 })
  }),
  http.get('/api/v1/me', () => problem(401, 'UNAUTHENTICATED', 'Authentication is required.')),
  http.get('/api/v1/settings', () =>
    HttpResponse.json({ theme: 'SYSTEM', defaultDiscoveryMode: 'SEARCH' }),
  ),
  http.get('/api/v1/profile', () => problem(404, 'NOT_FOUND', 'Profile not found')),
  http.get('/api/v1/profile/options', () => HttpResponse.json(profileOptions)),
  http.get('/api/v1/discovery/options', () => HttpResponse.json(discoveryOptions)),
  // A new user: empty library, no ideas, no history.
  http.get('/api/v1/saved-projects/options', () => HttpResponse.json(libraryOptions)),
  http.get('/api/v1/saved-projects', () => HttpResponse.json(emptyPage)),
  http.get('/api/v1/ideas', () => HttpResponse.json(emptyPage)),
  http.get('/api/v1/discovery/requests', () => HttpResponse.json(emptyPage)),
  // No roadmaps yet.
  http.get('/api/v1/roadmaps/options', () => HttpResponse.json(roadmapOptions)),
  http.get('/api/v1/ideas/:ideaId/roadmap', () => problem(404, 'NOT_FOUND', 'Roadmap not found')),
  http.get('/api/v1/ideas/:ideaId/roadmaps', () => HttpResponse.json([])),
  // No explorations yet.
  http.get('/api/v1/explore/options', () => HttpResponse.json(exploreOptions)),
  http.get('/api/v1/ideas/:ideaId/explorations', () => HttpResponse.json([])),
  // No mentor conversations yet.
  http.get('/api/v1/ideas/:ideaId/mentor/conversations', () => HttpResponse.json([])),
]

export const server = setupServer(...handlers)
