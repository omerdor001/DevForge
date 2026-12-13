/**
 * Thin fetch wrapper for the DevForge API.
 *
 * - Same-origin requests with the session cookie (`credentials: 'same-origin'`).
 * - Echoes the `XSRF-TOKEN` cookie in `X-XSRF-TOKEN` on state-changing requests and
 *   transparently re-fetches the token once if the server reports `CSRF_INVALID`.
 * - Turns RFC 9457 problem responses into a typed {@link ApiError}.
 */

export const API_BASE = '/api/v1'

export interface FieldError {
  field: string
  message: string
}

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly fieldErrors: FieldError[]
  readonly retryAfterSeconds?: number

  constructor(init: {
    status: number
    code: string
    message: string
    fieldErrors?: FieldError[]
    retryAfterSeconds?: number
  }) {
    super(init.message)
    this.name = 'ApiError'
    this.status = init.status
    this.code = init.code
    this.fieldErrors = init.fieldErrors ?? []
    this.retryAfterSeconds = init.retryAfterSeconds
  }
}

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS'])

function readCookie(name: string): string | undefined {
  const prefix = `${name}=`
  return document.cookie
    .split(';')
    .map((part) => part.trim())
    .find((part) => part.startsWith(prefix))
    ?.slice(prefix.length)
}

export async function ensureCsrfToken(force = false): Promise<void> {
  if (!force && readCookie('XSRF-TOKEN')) return
  await fetch(`${API_BASE}/auth/csrf`, { credentials: 'same-origin' })
}

async function toApiError(response: Response): Promise<ApiError> {
  let body: Record<string, unknown> = {}
  try {
    body = (await response.json()) as Record<string, unknown>
  } catch {
    // Non-JSON error (e.g. proxy failure): fall through to defaults.
  }
  const retryAfter = response.headers.get('Retry-After')
  return new ApiError({
    status: response.status,
    code: typeof body.code === 'string' ? body.code : `HTTP_${response.status}`,
    message:
      typeof body.detail === 'string' && body.detail
        ? body.detail
        : response.status >= 500
          ? 'The server is having trouble right now. Please try again.'
          : 'The request could not be completed.',
    fieldErrors: Array.isArray(body.errors) ? (body.errors as FieldError[]) : [],
    retryAfterSeconds: retryAfter ? Number(retryAfter) : undefined,
  })
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  body?: unknown
  signal?: AbortSignal
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? 'GET'
  const unsafe = !SAFE_METHODS.has(method)

  const send = async (): Promise<Response> => {
    const headers: Record<string, string> = { Accept: 'application/json' }
    if (options.body !== undefined) headers['Content-Type'] = 'application/json'
    if (unsafe) {
      const token = readCookie('XSRF-TOKEN')
      if (token) headers['X-XSRF-TOKEN'] = decodeURIComponent(token)
    }
    return fetch(`${API_BASE}${path}`, {
      method,
      headers,
      credentials: 'same-origin',
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      signal: options.signal,
    })
  }

  if (unsafe) await ensureCsrfToken()
  let response = await send()

  if (unsafe && response.status === 403) {
    const error = await toApiError(response.clone())
    if (error.code === 'CSRF_INVALID') {
      await ensureCsrfToken(true)
      response = await send()
    }
  }

  if (!response.ok) throw await toApiError(response)
  if (response.status === 204 || response.headers.get('Content-Length') === '0') {
    return undefined as T
  }
  // 202 Accepted (e.g. password reset) carries no body, and chunked responses have no length.
  const text = await response.text()
  return (text ? JSON.parse(text) : undefined) as T
}

/** A file the server sends as an attachment, named by its `Content-Disposition` header. */
export interface Download {
  blob: Blob
  filename: string
}

/** GETs a non-JSON resource (e.g. an export); errors are still {@link ApiError}s. */
export async function apiDownload(
  path: string,
  accept: string,
  fallbackName: string,
): Promise<Download> {
  const response = await fetch(`${API_BASE}${path}`, {
    headers: { Accept: `${accept}, application/problem+json` },
    credentials: 'same-origin',
  })
  if (!response.ok) throw await toApiError(response)
  const disposition = response.headers.get('Content-Disposition') ?? ''
  const filename = /filename="([^"]+)"/.exec(disposition)?.[1] ?? fallbackName
  return { blob: await response.blob(), filename }
}
