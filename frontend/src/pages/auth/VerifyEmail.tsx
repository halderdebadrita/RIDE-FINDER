import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { MailCheck } from 'lucide-react'
import { api, ApiError } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import type { Me } from '@/lib/types'
import { Button, Notice, Spinner, TextInput } from '@/components/ui'
import { AuthLayout } from './AuthLayout'

export default function VerifyEmail() {
  const [params] = useSearchParams()
  const token = params.get('token')
  const location = useLocation()
  const navigate = useNavigate()
  const { user } = useAuth()
  const state = (location.state ?? {}) as { email?: string; justRegistered?: boolean }
  const [email, setEmail] = useState(state.email ?? user?.email ?? '')
  const [status, setStatus] = useState<'idle' | 'verifying' | 'done' | 'error'>(token ? 'verifying' : 'idle')
  const [message, setMessage] = useState<string | null>(null)
  const [sending, setSending] = useState(false)
  const ran = useRef(false)

  useEffect(() => {
    if (!token || ran.current) return
    ran.current = true
    // Verifying does not sign you in (the link may be opened on another device), so continue at sign-in.
    api<{ user: Me }>('/auth/verify-email', { body: { token }, auth: false })
      .then((res) => {
        setStatus('done')
        setTimeout(() => navigate('/login', { replace: true, state: { verified: true, email: res.user.email } }), 1200)
      })
      .catch((err) => {
        setStatus('error')
        setMessage(err instanceof ApiError ? err.message : 'This link could not be verified.')
      })
  }, [token, navigate])

  useEffect(() => {
    if (!token && user?.emailVerified) navigate('/dashboard', { replace: true })
  }, [token, user, navigate])

  async function resend() {
    setSending(true)
    try {
      const res = await api<{ message: string }>('/auth/resend-verification', { body: { email }, auth: false })
      setMessage(res.message)
    } catch (err) {
      setMessage(err instanceof ApiError ? err.message : 'Couldn’t send a new link.')
    } finally {
      setSending(false)
    }
  }

  if (status === 'verifying') return <AuthLayout title="Verifying your email"><Spinner label="Checking your link" /></AuthLayout>
  if (status === 'done')
    return (
      <AuthLayout title="You’re verified" subtitle="Your SRM email is confirmed. Sign in to finish setting up.">
        <Notice tone="ok">Email verified.</Notice>
      </AuthLayout>
    )

  return (
    <AuthLayout
      title={status === 'error' ? 'Link didn’t work' : 'Check your inbox'}
      subtitle={status === 'error' ? 'Verification links expire after 24 hours and work once.' : <>We sent a verification link to <strong>{email || 'your SRM email'}</strong>. Open it to activate your account.</>}
      footer={<Link to="/login" className="font-semibold text-ink-900 underline underline-offset-4">Back to sign in</Link>}
    >
      <div className="space-y-4">
        {status !== 'error' && (
          <div className="flex items-center gap-3 rounded-2xl bg-ink-900 p-4 text-paper">
            <MailCheck className="size-6 shrink-0 text-signal-400" aria-hidden />
            <p className="text-[14px]">Can’t find it? Check spam, or request a new link below.</p>
          </div>
        )}
        {message && <Notice tone={status === 'error' && !sending ? 'danger' : 'info'}>{message}</Notice>}
        <TextInput label="SRM email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} />
        <Button block variant="secondary" loading={sending} disabled={!email} onClick={resend}>Send a new link</Button>
      </div>
    </AuthLayout>
  )
}
