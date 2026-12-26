/**
 * API client. The access token lives only in memory (never localStorage); the refresh token is an HttpOnly cookie
 * scoped to /api/v1/auth. On a 401 the client performs one single-flight refresh and retries the request.
 */
import type { Me } from './types'

const BASE = (import.meta.env.VITE_API_BASE_URL as string | undefined) ?? ''

let accessToken: string | null = null
let refreshing: Promise<boolean> | null = null
type SessionListener = (user: Me | null) => void
const listeners = new Set<SessionListener>()

export function getAccessToken() {
  return accessToken
}

export function setSession(token: string | null, user?: Me | null) {
  accessToken = token
  if (user !== undefined) listeners.forEach((l) => l(user))
}

export function onSession(listener: SessionListener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export class ApiError extends Error {
  status: number
  code: string
  fieldErrors?: Record<string, string>

  constructor(status: number, code: string, message: string, fieldErrors?: Record<string, string>) {
    super(message)
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
  }
}

/** Exchanges the refresh cookie for a new access token. Concurrent callers share one request. */
export function refreshSession(): Promise<boolean> {
  if (!refreshing) {
    refreshing = (async () => {
      try {
        const res = await fetch(`${BASE}/api/v1/auth/refresh`, {
          method: 'POST',
          credentials: 'include',
          headers: { 'X-Requested-With': 'RideFinder' },
        })
        if (!res.ok) {
          // Only an explicit rejection ends the session; 429/5xx are transient.
          if (res.status === 401 || res.status === 403) setSession(null, null)
          return false
        }
        const body = await res.json()
        setSession(body.accessToken, body.user)
        return true
      } catch {
        return false
      } finally {
        setTimeout(() => (refreshing = null), 0)
      }
    })()
  }
  return refreshing
}

interface Options {
  method?: string
  body?: unknown
  form?: FormData
  auth?: boolean
  retry?: boolean
  headers?: Record<string, string>
}

export async function api<T = unknown>(path: string, opts: Options = {}): Promise<T> {
  const { method = opts.body || opts.form ? 'POST' : 'GET', body, form, auth = true, retry = true } = opts
  const headers: Record<string, string> = { Accept: 'application/json', ...(opts.headers ?? {}) }
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (auth && accessToken) headers.Authorization = `Bearer ${accessToken}`

  let res: Response
  try {
    res = await fetch(`${BASE}/api/v1${path}`, {
      method,
      headers,
      credentials: 'include',
      body: form ?? (body !== undefined ? JSON.stringify(body) : undefined),
    })
  } catch {
    throw new ApiError(0, 'NETWORK', 'Can’t reach Ride Finder. Check your connection and try again.')
  }

  if (res.status === 401 && auth && retry) {
    if (await refreshSession()) return api<T>(path, { ...opts, retry: false })
  }
  if (res.status === 204) return undefined as T
  const text = await res.text()
  const data = text ? safeJson(text) : undefined
  if (!res.ok) {
    const d = (data ?? {}) as { code?: string; message?: string; fieldErrors?: Record<string, string> }
    throw new ApiError(res.status, d.code ?? 'ERROR', d.message ?? `Request failed (${res.status})`, d.fieldErrors)
  }
  return data as T
}

function safeJson(text: string) {
  try {
    return JSON.parse(text)
  } catch {
    return undefined
  }
}

export function errorMessage(err: unknown) {
  if (err instanceof ApiError) return err.message
  if (err instanceof Error) return err.message
  return 'Something went wrong'
}
