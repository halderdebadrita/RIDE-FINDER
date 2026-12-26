import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { api, onSession, refreshSession, setSession } from './api'
import type { Me } from './types'

type Status = 'loading' | 'authenticated' | 'anonymous'

interface AuthContextValue {
  user: Me | null
  status: Status
  login: (email: string, password: string) => Promise<Me>
  logout: () => Promise<void>
  setUser: (u: Me) => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUserState] = useState<Me | null>(null)
  const [status, setStatus] = useState<Status>('loading')
  const qc = useQueryClient()

  useEffect(() => {
    const off = onSession((u) => {
      setUserState(u)
      setStatus(u ? 'authenticated' : 'anonymous')
    })
    // Restore the session from the HttpOnly refresh cookie (if any).
    refreshSession().then((ok) => {
      if (!ok) setStatus('anonymous')
    })
    return () => {
      off()
    }
  }, [])

  const login = useCallback(async (email: string, password: string) => {
    const res = await api<{ accessToken: string; user: Me }>('/auth/login', {
      body: { email, password },
      auth: false,
    })
    setSession(res.accessToken, res.user)
    return res.user
  }, [])

  const logout = useCallback(async () => {
    try {
      await api('/auth/logout', { method: 'POST', auth: false, headers: { 'X-Requested-With': 'RideFinder' } })
    } catch {
      // The server session may already be gone (e.g. after "sign out everywhere"); local sign-out still proceeds.
    } finally {
      setSession(null, null)
      qc.clear()
    }
  }, [qc])

  const setUser = useCallback((u: Me) => {
    setUserState(u)
  }, [])

  const value = useMemo(() => ({ user, status, login, logout, setUser }), [user, status, login, logout, setUser])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
