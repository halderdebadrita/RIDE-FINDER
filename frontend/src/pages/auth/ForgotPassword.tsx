import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api, errorMessage } from '@/lib/api'
import { Button, Notice, TextInput } from '@/components/ui'
import { AuthLayout } from './AuthLayout'

export default function ForgotPassword() {
  const [email, setEmail] = useState('')
  const [done, setDone] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setLoading(true)
    setError(null)
    try {
      const res = await api<{ message: string }>('/auth/forgot-password', { body: { email }, auth: false })
      setDone(res.message)
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }

  return (
    <AuthLayout title="Reset your password" subtitle="We’ll email you a link to choose a new one." footer={<Link to="/login" className="font-semibold text-ink-900 underline underline-offset-4">Back to sign in</Link>}>
      {done ? (
        <Notice tone="ok">{done}</Notice>
      ) : (
        <form onSubmit={submit} className="space-y-4">
          {error && <Notice tone="danger">{error}</Notice>}
          <TextInput label="SRM email" type="email" required autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} />
          <Button type="submit" block size="lg" loading={loading}>Send reset link</Button>
        </form>
      )}
    </AuthLayout>
  )
}
