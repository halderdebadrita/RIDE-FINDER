import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus, Trash2 } from 'lucide-react'
import { api, ApiError, errorMessage } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { disconnectRealtime } from '@/lib/realtime'
import type { EmergencyContact, Gender, Me, Preferences } from '@/lib/types'
import { Button, Notice, PageHeader, SelectInput, Skeleton, TextArea, TextInput, Toggle } from '@/components/ui'
import { useToast } from '@/components/Toast'

export default function Settings() {
  return (
    <div className="mx-auto max-w-2xl space-y-5">
      <PageHeader title="Settings" />
      <ProfileForm />
      <PreferencesForm />
      <EmergencyContacts />
      <PasswordForm />
      <Sessions />
    </div>
  )
}

function Section({ title, description, children }: { title: string; description?: string; children: React.ReactNode }) {
  return (
    <section className="card p-5">
      <h2 className="text-lg font-semibold">{title}</h2>
      {description && <p className="mt-0.5 text-[14px] text-ink-500">{description}</p>}
      <div className="mt-4">{children}</div>
    </section>
  )
}

function ProfileForm() {
  const { user, setUser } = useAuth()
  const toast = useToast()
  const [form, setForm] = useState({
    fullName: user!.fullName,
    department: user!.department ?? '',
    yearOfStudy: String(user!.yearOfStudy ?? ''),
    gender: user!.gender,
    phone: user!.phone ?? '',
    bio: user!.bio ?? '',
    contactPreference: user!.contactPreference,
  })
  const [errors, setErrors] = useState<Record<string, string>>({})
  const mut = useMutation({
    mutationFn: () => api<Me>('/users/me', { method: 'PATCH', body: { ...form, yearOfStudy: form.yearOfStudy ? Number(form.yearOfStudy) : undefined, phone: form.phone.trim() } }),
    onSuccess: (me) => {
      setUser(me)
      setErrors({})
      toast('Profile saved.')
    },
    onError: (err) => err instanceof ApiError && err.fieldErrors && setErrors(err.fieldErrors),
  })
  const set = (k: keyof typeof form) => (e: { target: { value: string } }) => setForm({ ...form, [k]: e.target.value })
  return (
    <Section title="Profile" description={`Signed in as ${user!.email}`}>
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); mut.mutate() }}>
        <TextInput label="Full name" value={form.fullName} error={errors.fullName} onChange={set('fullName')} />
        <div className="grid grid-cols-[1fr_120px] gap-3">
          <TextInput label="Department" value={form.department} error={errors.department} onChange={set('department')} />
          <SelectInput label="Year" value={form.yearOfStudy} onChange={set('yearOfStudy')}>
            {[1, 2, 3, 4, 5, 6].map((y) => <option key={y} value={y}>Year {y}</option>)}
          </SelectInput>
        </div>
        <SelectInput label="Gender" hint="Private. Only used to enforce women-only rides." value={form.gender} onChange={(e) => setForm({ ...form, gender: e.target.value as Gender })}>
          <option value="UNDISCLOSED">Prefer not to say</option>
          <option value="FEMALE">Woman</option>
          <option value="MALE">Man</option>
          <option value="NON_BINARY">Non-binary</option>
        </SelectInput>
        <TextInput label="Phone" type="tel" value={form.phone} error={errors.phone} onChange={set('phone')} />
        <SelectInput label="Preferred contact" value={form.contactPreference} onChange={(e) => setForm({ ...form, contactPreference: e.target.value as Me['contactPreference'] })}>
          <option value="IN_APP">In-app chat only</option>
          <option value="PHONE">Phone</option>
          <option value="BOTH">Chat or phone</option>
        </SelectInput>
        <TextArea label="Bio" maxLength={300} value={form.bio} onChange={set('bio')} />
        {mut.isError && <Notice tone="danger">{errorMessage(mut.error)}</Notice>}
        <div className="flex justify-end"><Button type="submit" loading={mut.isPending}>Save profile</Button></div>
      </form>
    </Section>
  )
}

function PreferencesForm() {
  const { user } = useAuth()
  const qc = useQueryClient()
  const toast = useToast()
  const q = useQuery({ queryKey: ['preferences'], queryFn: () => api<Preferences>('/users/me/preferences') })
  const [prefs, setPrefs] = useState<Preferences | null>(null)
  useEffect(() => {
    if (q.data) setPrefs(q.data)
  }, [q.data])
  const mut = useMutation({
    mutationFn: (p: Preferences) => api<Preferences>('/users/me/preferences', { method: 'PUT', body: p }),
    onSuccess: (p) => {
      qc.setQueryData(['preferences'], p)
      toast('Preferences saved.')
    },
    onError: (err) => {
      toast(errorMessage(err), 'error')
      setPrefs(q.data ?? null)
    },
  })
  const update = (k: keyof Preferences) => (v: boolean) => {
    const next = { ...prefs!, [k]: v }
    setPrefs(next)
    mut.mutate(next)
  }
  return (
    <Section title="Notifications and privacy">
      {!prefs ? (
        <Skeleton className="h-40" />
      ) : (
        <div className="divide-y divide-line">
          <Toggle label="Email notifications" description="Request updates, approvals and cancellations." checked={prefs.emailNotifications} onChange={update('emailNotifications')} />
          <Toggle label="Saved-route alerts" description="Tell me when a matching ride is posted." checked={prefs.rideAlerts} onChange={update('rideAlerts')} />
          <Toggle label="Chat emails" description="Email me about new group chat messages." checked={prefs.chatEmailNotifications} onChange={update('chatEmailNotifications')} />
          <Toggle label="Share my phone with confirmed co-riders" description="Only people confirmed on the same ride can see it." checked={prefs.sharePhoneWithParticipants} onChange={update('sharePhoneWithParticipants')} />
          {user?.gender === 'FEMALE' && <Toggle label="Make my rides women-only by default" checked={prefs.womenOnlyDefault} onChange={update('womenOnlyDefault')} />}
        </div>
      )}
    </Section>
  )
}

function EmergencyContacts() {
  const qc = useQueryClient()
  const toast = useToast()
  const q = useQuery({ queryKey: ['emergency-contacts'], queryFn: () => api<EmergencyContact[]>('/users/me/emergency-contacts') })
  const [form, setForm] = useState({ name: '', phone: '', relationship: '' })
  const [adding, setAdding] = useState(false)
  const add = useMutation({
    mutationFn: () => api('/users/me/emergency-contacts', { body: { ...form, relationship: form.relationship || undefined } }),
    onSuccess: () => {
      setForm({ name: '', phone: '', relationship: '' })
      setAdding(false)
      toast('Emergency contact added.')
      qc.invalidateQueries({ queryKey: ['emergency-contacts'] })
    },
  })
  const remove = useMutation({
    mutationFn: (id: string) => api(`/users/me/emergency-contacts/${id}`, { method: 'DELETE' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['emergency-contacts'] }),
  })
  const fieldErrors = add.error instanceof ApiError ? add.error.fieldErrors ?? {} : {}
  return (
    <Section title="Emergency contacts" description="Up to 3 people you trust. Shown only on trip-share links where you choose to include them.">
      {q.isLoading ? (
        <Skeleton className="h-16" />
      ) : (
        <ul className="divide-y divide-line">
          {q.data?.map((c) => (
            <li key={c.id} className="flex items-center justify-between gap-3 py-2.5">
              <div>
                <p className="font-medium">{c.name}{c.relationship && <span className="font-normal text-ink-500"> · {c.relationship}</span>}</p>
                <p className="text-[14px] text-ink-500">{c.phone}</p>
              </div>
              <Button size="sm" variant="ghost" className="text-danger" aria-label={`Remove ${c.name}`} icon={<Trash2 className="size-4" />} onClick={() => remove.mutate(c.id)} />
            </li>
          ))}
          {q.data?.length === 0 && <li className="py-2 text-[14px] text-ink-500">No emergency contacts yet.</li>}
        </ul>
      )}
      {adding ? (
        <form className="mt-3 space-y-3 rounded-xl bg-paper-2 p-3" onSubmit={(e) => { e.preventDefault(); add.mutate() }}>
          <div className="grid gap-3 sm:grid-cols-2">
            <TextInput label="Name" required value={form.name} error={fieldErrors.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
            <TextInput label="Phone" type="tel" required value={form.phone} error={fieldErrors.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} />
          </div>
          <TextInput label="Relationship (optional)" placeholder="Parent, roommate…" value={form.relationship} onChange={(e) => setForm({ ...form, relationship: e.target.value })} />
          {add.isError && !Object.keys(fieldErrors).length && <Notice tone="danger">{errorMessage(add.error)}</Notice>}
          <div className="flex justify-end gap-2">
            <Button variant="ghost" onClick={() => setAdding(false)}>Cancel</Button>
            <Button type="submit" loading={add.isPending}>Add contact</Button>
          </div>
        </form>
      ) : (
        (q.data?.length ?? 0) < 3 && <Button className="mt-3" variant="secondary" size="sm" icon={<Plus className="size-4" />} onClick={() => setAdding(true)}>Add contact</Button>
      )}
    </Section>
  )
}

function PasswordForm() {
  const toast = useToast()
  const [form, setForm] = useState({ currentPassword: '', newPassword: '', confirm: '' })
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)
  async function submit(e: FormEvent) {
    e.preventDefault()
    if (form.newPassword !== form.confirm) return setError('New passwords don’t match.')
    setLoading(true)
    setError(null)
    try {
      await api('/auth/change-password', { body: { currentPassword: form.currentPassword, newPassword: form.newPassword } })
      setForm({ currentPassword: '', newPassword: '', confirm: '' })
      toast('Password changed. Other devices have been signed out.')
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }
  return (
    <Section title="Password">
      <form className="space-y-3" onSubmit={submit}>
        <TextInput label="Current password" type="password" autoComplete="current-password" value={form.currentPassword} onChange={(e) => setForm({ ...form, currentPassword: e.target.value })} />
        <div className="grid gap-3 sm:grid-cols-2">
          <TextInput label="New password" type="password" autoComplete="new-password" hint="8+ characters, a letter and a number" value={form.newPassword} onChange={(e) => setForm({ ...form, newPassword: e.target.value })} />
          <TextInput label="Confirm new password" type="password" autoComplete="new-password" value={form.confirm} onChange={(e) => setForm({ ...form, confirm: e.target.value })} />
        </div>
        {error && <Notice tone="danger">{error}</Notice>}
        <div className="flex justify-end"><Button type="submit" loading={loading} disabled={!form.currentPassword || !form.newPassword}>Change password</Button></div>
      </form>
    </Section>
  )
}

function Sessions() {
  const { logout } = useAuth()
  const navigate = useNavigate()
  const toast = useToast()
  const [loading, setLoading] = useState(false)
  async function everywhere() {
    setLoading(true)
    try {
      await api('/auth/logout-all', { method: 'POST', headers: { 'X-Requested-With': 'RideFinder' } })
      disconnectRealtime()
      await logout()
      toast('Signed out on all devices.')
      navigate('/login')
    } catch (err) {
      toast(errorMessage(err), 'error')
    } finally {
      setLoading(false)
    }
  }
  return (
    <Section title="Sessions" description="Lost a phone or used a shared computer? Sign out everywhere.">
      <Button variant="secondary" loading={loading} onClick={everywhere}>Sign out of all devices</Button>
    </Section>
  )
}
