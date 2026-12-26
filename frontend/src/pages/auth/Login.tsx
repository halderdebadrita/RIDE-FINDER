import { useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { ApiError } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { loginSchema, zodErrors, type FieldErrors } from '@/lib/schemas'
import { Button, Notice, TextInput } from '@/components/ui'
import { AuthLayout } from './AuthLayout'

export default function Login() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const arrival = location.state as { verified?: boolean; reset?: boolean; email?: string } | null
  const [form, setForm] = useState({ email: arrival?.email ?? '', password: '' })
  const [errors, setErrors] = useState<FieldErrors>({})
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    const parsed = loginSchema.safeParse(form)
    if (!parsed.success) return setErrors(zodErrors(parsed.error))
    setErrors({})
    setError(null)
    setLoading(true)
    try {
      const user = await login(parsed.data.email, parsed.data.password)
      const from = (location.state as { from?: string } | null)?.from
      if (!user.emailVerified) navigate('/verify-email', { state: { email: user.email } })
      else if (!user.onboarded) navigate('/onboarding')
      else navigate(from && from !== '/login' ? from : '/dashboard', { replace: true })
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Couldn’t sign in. Try again.')
    } finally {
      setLoading(false)
    }
  }

  return (
    <AuthLayout title="Welcome back" subtitle="Sign in with your SRM email." footer={<>New to Ride Finder? <Link className="font-semibold text-ink-900 underline underline-offset-4" to="/register">Create an account</Link></>}>
      <form onSubmit={submit} className="space-y-4" noValidate>
        {error && <Notice tone="danger">{error}</Notice>}
        {!error && arrival?.verified && <Notice tone="ok">Email verified. Sign in to finish setting up your account.</Notice>}
        <TextInput label="SRM email" type="email" autoComplete="email" placeholder="you@srmist.edu.in" value={form.email} error={errors.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
        <TextInput label="Password" type="password" autoComplete="current-password" value={form.password} error={errors.password} onChange={(e) => setForm({ ...form, password: e.target.value })} />
        <div className="flex justify-end">
          <Link to="/forgot-password" className="text-[14px] font-medium text-ink-700 underline-offset-4 hover:underline">Forgot password?</Link>
        </div>
        <Button type="submit" block size="lg" loading={loading}>Sign in</Button>
      </form>
    </AuthLayout>
  )
}
