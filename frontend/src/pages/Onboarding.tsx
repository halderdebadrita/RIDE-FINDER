import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, errorMessage } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import type { Gender, Me } from '@/lib/types'
import { Button, Notice, SelectInput, TextArea, TextInput } from '@/components/ui'
import { Logo } from '@/components/Logo'

export default function Onboarding() {
  const { user, setUser } = useAuth()
  const navigate = useNavigate()
  const [form, setForm] = useState({
    gender: (user?.gender ?? 'UNDISCLOSED') as Gender,
    phone: user?.phone ?? '',
    bio: user?.bio ?? '',
    contactPreference: user?.contactPreference ?? 'IN_APP',
  })
  const [error, setError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [saving, setSaving] = useState(false)

  async function save(skip = false) {
    setSaving(true)
    setError(null)
    try {
      const body = skip ? { onboarded: true } : { ...form, phone: form.phone.trim(), onboarded: true }
      const me = await api<Me>('/users/me', { method: 'PATCH', body })
      setUser(me)
      navigate('/dashboard', { replace: true })
    } catch (err) {
      const e = err as { fieldErrors?: Record<string, string> }
      if (e.fieldErrors) setFieldErrors(e.fieldErrors)
      setError(errorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="min-h-dvh px-5 py-8">
      <div className="mx-auto max-w-lg">
        <Logo />
        <h1 className="mt-10 text-3xl font-semibold">Hi {user?.fullName.split(' ')[0]}, let’s set you up</h1>
        <p className="mt-2 text-[15px] text-ink-500">A few details help us keep rides safe. You can change these any time in Settings.</p>
        <div className="card mt-8 space-y-5 p-5">
          {error && <Notice tone="danger">{error}</Notice>}
          <SelectInput
            label="Gender"
            hint="Only used to enforce women-only rides. Never shown on your profile."
            value={form.gender}
            onChange={(e) => setForm({ ...form, gender: e.target.value as Gender })}
          >
            <option value="UNDISCLOSED">Prefer not to say</option>
            <option value="FEMALE">Woman</option>
            <option value="MALE">Man</option>
            <option value="NON_BINARY">Non-binary</option>
          </SelectInput>
          <TextInput label="Phone (optional)" type="tel" placeholder="+91 98xxxxxxx" hint="Shared only with confirmed ride members, and only if you allow it." value={form.phone} error={fieldErrors.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} />
          <SelectInput label="How should co-riders reach you?" value={form.contactPreference} onChange={(e) => setForm({ ...form, contactPreference: e.target.value as Me['contactPreference'] })}>
            <option value="IN_APP">In-app chat only</option>
            <option value="PHONE">Phone</option>
            <option value="BOTH">Chat or phone</option>
          </SelectInput>
          <TextArea label="Short bio (optional)" maxLength={300} placeholder="3rd year CSE, usually heading to Tambaram on Fridays." value={form.bio} onChange={(e) => setForm({ ...form, bio: e.target.value })} />
          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            <Button variant="ghost" onClick={() => save(true)} disabled={saving}>Skip for now</Button>
            <Button onClick={() => save(false)} loading={saving}>Continue</Button>
          </div>
        </div>
      </div>
    </div>
  )
}
