import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { api, errorMessage } from '@/lib/api'
import { resetSchema, zodErrors, type FieldErrors } from '@/lib/schemas'
import { Button, Notice, TextInput } from '@/components/ui'
import { useToast } from '@/components/Toast'
import { AuthLayout } from './AuthLayout'

export default function ResetPassword() {
  const [params] = useSearchParams()
  const token = params.get('token') ?? ''
  const navigate = useNavigate()
  const toast = useToast()
  const [form, setForm] = useState({ password: '', confirm: '' })
  const [errors, setErrors] = useState<FieldErrors>({})
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    const parsed = resetSchema.safeParse(form)
    if (!parsed.success) return setErrors(zodErrors(parsed.error))
    setErrors({})
    setLoading(true)
    try {
      await api('/auth/reset-password', { body: { token, password: parsed.data.password }, auth: false })
      toast('Password updated. Sign in with your new password.')
      navigate('/login')
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }

  if (!token)
    return (
      <AuthLayout title="Missing reset link" footer={<Link to="/forgot-password" className="font-semibold underline">Request a new link</Link>}>
        <Notice tone="warn">Open the link from your email to reset your password.</Notice>
      </AuthLayout>
    )

  return (
    <AuthLayout title="Choose a new password" subtitle="This signs you out on every device.">
      <form onSubmit={submit} className="space-y-4" noValidate>
        {error && <Notice tone="danger">{error}</Notice>}
        <TextInput label="New password" type="password" autoComplete="new-password" hint="8+ characters with a letter and a number" value={form.password} error={errors.password} onChange={(e) => setForm({ ...form, password: e.target.value })} />
        <TextInput label="Confirm password" type="password" autoComplete="new-password" value={form.confirm} error={errors.confirm} onChange={(e) => setForm({ ...form, confirm: e.target.value })} />
        <Button type="submit" block size="lg" loading={loading}>Update password</Button>
      </form>
    </AuthLayout>
  )
}
