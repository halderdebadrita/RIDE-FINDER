import { afterEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError, getAccessToken, setSession } from '@/lib/api'
import { jsonResponse } from './utils'

afterEach(() => {
  vi.restoreAllMocks()
  setSession(null)
})

describe('api client', () => {
  it('keeps the access token in memory and never in localStorage', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(jsonResponse({ ok: true }))
    setSession('token-abc')
    await api('/rides')
    const headers = fetchMock.mock.calls[0][1]!.headers as Record<string, string>
    expect(headers.Authorization).toBe('Bearer token-abc')
    expect(window.localStorage.length).toBe(0)
    expect(window.sessionStorage.length).toBe(0)
  })

  it('refreshes once on 401 and retries, sharing one refresh between parallel calls', async () => {
    setSession('expired')
    let refreshes = 0
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input)
      if (url.endsWith('/auth/refresh')) {
        refreshes++
        expect((init!.headers as Record<string, string>)['X-Requested-With']).toBe('RideFinder')
        return jsonResponse({ accessToken: 'fresh', user: { id: 'u1' } })
      }
      const auth = (init!.headers as Record<string, string>).Authorization
      return auth === 'Bearer fresh' ? jsonResponse({ ok: url }) : jsonResponse({ code: 'UNAUTHORIZED', message: 'expired' }, 401)
    })
    const [a, b] = await Promise.all([api<{ ok: string }>('/a'), api<{ ok: string }>('/b')])
    expect(a.ok).toContain('/a')
    expect(b.ok).toContain('/b')
    expect(refreshes).toBe(1)
    expect(getAccessToken()).toBe('fresh')
  })

  it('surfaces server error codes and field errors', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(jsonResponse({ code: 'EMAIL_DOMAIN_NOT_ALLOWED', message: 'Use your SRM email', fieldErrors: { email: 'bad' } }, 400))
    const err = (await api('/auth/register', { body: {}, auth: false }).catch((e) => e)) as ApiError
    expect(err).toBeInstanceOf(ApiError)
    expect(err.code).toBe('EMAIL_DOMAIN_NOT_ALLOWED')
    expect(err.fieldErrors?.email).toBe('bad')
  })
})
