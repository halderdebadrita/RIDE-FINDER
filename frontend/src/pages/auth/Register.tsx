import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api, ApiError } from '@/lib/api'
import { ALLOWED_DOMAINS, registerSchema, zodErrors, type FieldErrors } from '@/lib/schemas'
import { Button, Notice, SelectInput, TextInput } from '@/components/ui'
import { AuthLayout } from './AuthLayout'

export default function Register() {
  const navigate = useNavigate()
  const [form, setForm] = useState({ fullName: '', email: '', password: '', confirm: '', department: '', yearOfStudy: '' })
  const [errors, setErrors] = useState<FieldErrors>({})
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)
  const set = (k: keyof typeof form) => (e: { target: { value: string } }) => setForm({ ...form, [k]: e.target.value })

  async function submit(e: FormEvent) {
    e.preventDefault()
    const parsed = registerSchema.safeParse(form)
    if (!parsed.success) return setErrors(zodErrors(parsed.error))
    setErrors({})
    setError(null)
    setLoading(true)
    try {
      const { confirm: _confirm, ...body } = parsed.data
      void _confirm
      await api('/auth/register', { body, auth: false })
      navigate('/verify-email', { state: { email: body.email, justRegistered: true } })
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.fieldErrors) setErrors(err.fieldErrors)
        setError(err.code === 'EMAIL_TAKEN' ? 'An account with this email already exists. Try signing in.' : err.message)
      } else setError('Couldn’t create your account. Try again.')
    } finally {
      setLoading(false)
    }
  }

  return (
    <AuthLayout
      title="Create your account"
      subtitle={<>Only verified SRM students can join. Use your <strong>@{ALLOWED_DOMAINS[0]}</strong> address.</>}
      footer={<>Already have an account? <Link className="font-semibold text-ink-900 underline underline-offset-4" to="/login">Sign in</Link></>}
    >
      <form onSubmit={submit} className="space-y-4" noValidate>
        {error && <Notice tone="danger">{error}</Notice>}
        <TextInput label="Full name" autoComplete="name" value={form.fullName} error={errors.fullName} onChange={set('fullName')} />
        <TextInput label="SRM email" type="email" autoComplete="email" placeholder={`you@${ALLOWED_DOMAINS[0]}`} value={form.email} error={errors.email} onChange={set('email')} />
        <div className="grid grid-cols-[1fr_120px] gap-3">
          <TextInput label="Department" placeholder="e.g. CSE" value={form.department} error={errors.department} onChange={set('department')} />
          <SelectInput label="Year" value={form.yearOfStudy} error={errors.yearOfStudy} onChange={set('yearOfStudy')}>
            <option value="">Select</option>
            {[1, 2, 3, 4, 5, 6].map((y) => <option key={y} value={y}>Year {y}</option>)}
          </SelectInput>
        </div>
        <TextInput label="Password" type="password" autoComplete="new-password" hint="8+ characters with a letter and a number" value={form.password} error={errors.password} onChange={set('password')} />
        <TextInput label="Confirm password" type="password" autoComplete="new-password" value={form.confirm} error={errors.confirm} onChange={set('confirm')} />
        <p className="text-[13px] text-ink-500">
          Ride Finder helps students share costs on trips they’re already taking. It isn’t a taxi service and doesn’t employ drivers.
        </p>
        <Button type="submit" block size="lg" loading={loading}>Create account</Button>
      </form>
    </AuthLayout>
  )
}
