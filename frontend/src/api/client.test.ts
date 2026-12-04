import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'

import { problem, server } from '@/test/server'

import { ApiError, apiRequest } from './client'

describe('apiRequest', () => {
  it('fetches the CSRF token and echoes it on state-changing requests', async () => {
    let receivedToken: string | null = null
    server.use(
      http.post('/api/v1/things', ({ request }) => {
        receivedToken = request.headers.get('X-XSRF-TOKEN')
        return HttpResponse.json({ ok: true })
      }),
    )

    const result = await apiRequest<{ ok: boolean }>('/things', { method: 'POST', body: {} })

    expect(result).toEqual({ ok: true })
    expect(receivedToken).toBe('test-csrf-token')
  })

  it('retries once with a fresh token when the server reports CSRF_INVALID', async () => {
    document.cookie = 'XSRF-TOKEN=stale; path=/'
    let calls = 0
    server.use(
      http.post('/api/v1/things', ({ request }) => {
        calls += 1
        return request.headers.get('X-XSRF-TOKEN') === 'test-csrf-token'
          ? new HttpResponse(null, { status: 204 })
          : problem(403, 'CSRF_INVALID', 'Missing or invalid CSRF token.')
      }),
    )

    await expect(apiRequest('/things', { method: 'POST' })).resolves.toBeUndefined()
    expect(calls).toBe(2)
  })

  it('turns problem responses into ApiError with code, field errors and retry hint', async () => {
    server.use(
      http.post('/api/v1/things', () =>
        problem(400, 'VALIDATION_FAILED', 'One or more fields are invalid.', {
          errors: [{ field: 'email', message: 'must be a well-formed email address' }],
        }),
      ),
      http.get('/api/v1/limited', () =>
        HttpResponse.json(
          { status: 429, code: 'RATE_LIMITED', detail: 'Too many requests.' },
          { status: 429, headers: { 'Retry-After': '42' } },
        ),
      ),
    )

    const validation = await apiRequest('/things', { method: 'POST', body: {} }).catch((e) => e)
    expect(validation).toBeInstanceOf(ApiError)
    expect(validation).toMatchObject({
      status: 400,
      code: 'VALIDATION_FAILED',
      fieldErrors: [{ field: 'email', message: 'must be a well-formed email address' }],
    })

    const limited = await apiRequest('/limited').catch((e) => e)
    expect(limited).toMatchObject({ status: 429, code: 'RATE_LIMITED', retryAfterSeconds: 42 })
  })

  it('uses a generic message for non-JSON server errors', async () => {
    server.use(http.get('/api/v1/broken', () => new HttpResponse('Bad gateway', { status: 502 })))

    const error = await apiRequest('/broken').catch((e) => e)
    expect(error).toMatchObject({ status: 502, code: 'HTTP_502' })
    expect((error as ApiError).message).toMatch(/server is having trouble/i)
  })
})
