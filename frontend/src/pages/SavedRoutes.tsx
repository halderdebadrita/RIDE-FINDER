import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Bell, BellOff, Bookmark, Pencil, Plus, Search, Trash2 } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import type { Place, SavedRoute } from '@/lib/types'
import { PlacePicker } from '@/components/PlacePicker'
import { RouteLine } from '@/components/RideCard'
import { Badge, Button, EmptyState, ErrorState, Modal, Notice, PageHeader, Skeleton, TextInput, Toggle, cn } from '@/components/ui'
import { useToast } from '@/components/Toast'

const DAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']

export function daysLabel(mask: number) {
  if (mask === 127) return 'Every day'
  if (mask === 31) return 'Weekdays'
  if (mask === 96) return 'Weekends'
  return DAYS.filter((_, i) => mask & (1 << i)).join(', ')
}

interface Draft {
  id?: string
  label: string
  origin: Place | null
  destination: Place | null
  daysOfWeek: number
  windowStart: string
  windowEnd: string
  alertsEnabled: boolean
}

export default function SavedRoutes() {
  const location = useLocation()
  const navigate = useNavigate()
  const qc = useQueryClient()
  const toast = useToast()
  const preset = (location.state ?? {}) as { origin?: Place; destination?: Place }
  const q = useQuery({ queryKey: ['saved-routes'], queryFn: () => api<SavedRoute[]>('/saved-routes') })
  const [draft, setDraft] = useState<Draft | null>(
    preset.origin && preset.destination
      ? { label: '', origin: preset.origin, destination: preset.destination, daysOfWeek: 127, windowStart: '07:00', windowEnd: '21:00', alertsEnabled: true }
      : null,
  )

  const save = useMutation({
    mutationFn: (d: Draft) =>
      api(`/saved-routes${d.id ? `/${d.id}` : ''}`, {
        method: d.id ? 'PUT' : 'POST',
        body: { label: d.label.trim(), origin: d.origin, destination: d.destination, daysOfWeek: d.daysOfWeek, windowStart: d.windowStart, windowEnd: d.windowEnd, alertsEnabled: d.alertsEnabled },
      }),
    onSuccess: (_r, d) => {
      toast(d.id ? 'Route updated.' : 'Route saved. We’ll alert you about matching rides.')
      setDraft(null)
      qc.invalidateQueries({ queryKey: ['saved-routes'] })
    },
  })
  const remove = useMutation({
    mutationFn: (id: string) => api(`/saved-routes/${id}`, { method: 'DELETE' }),
    onSuccess: () => {
      toast('Route removed.')
      qc.invalidateQueries({ queryKey: ['saved-routes'] })
    },
    onError: (err) => toast(errorMessage(err), 'error'),
  })
  const toggleAlerts = (r: SavedRoute) =>
    save.mutate({ ...r, windowStart: r.windowStart.slice(0, 5), windowEnd: r.windowEnd.slice(0, 5), alertsEnabled: !r.alertsEnabled })

  const invalid = draft && (!draft.label.trim() || !draft.origin || !draft.destination || draft.daysOfWeek === 0 || draft.windowEnd <= draft.windowStart)

  return (
    <div className="mx-auto max-w-3xl">
      <PageHeader
        title="Saved routes"
        subtitle="Trips you take often. We’ll notify you when a ride overlapping them is posted."
        action={<Button size="sm" icon={<Plus className="size-4" />} disabled={(q.data?.length ?? 0) >= 10} onClick={() => setDraft({ label: '', origin: null, destination: null, daysOfWeek: 127, windowStart: '07:00', windowEnd: '21:00', alertsEnabled: true })}>Add route</Button>}
      />
      {q.isLoading ? (
        <Skeleton className="h-32" />
      ) : q.isError ? (
        <ErrorState message={errorMessage(q.error)} onRetry={() => q.refetch()} />
      ) : q.data!.length === 0 ? (
        <div className="card"><EmptyState icon={<Bookmark className="size-6" />} title="No saved routes yet" body="Save your weekly trip home or your usual airport run." /></div>
      ) : (
        <ul className="space-y-3">
          {q.data!.map((r) => (
            <li key={r.id} className="card p-4">
              <div className="flex items-start justify-between gap-3">
                <div className="min-w-0 flex-1">
                  <p className="font-semibold">{r.label}</p>
                  <p className="text-[13px] text-ink-500">{daysLabel(r.daysOfWeek)} · {r.windowStart.slice(0, 5)}–{r.windowEnd.slice(0, 5)}</p>
                </div>
                <Badge tone={r.alertsEnabled ? 'ok' : 'neutral'}>{r.alertsEnabled ? 'Alerts on' : 'Alerts off'}</Badge>
              </div>
              <div className="mt-3"><RouteLine from={r.origin.name} to={r.destination.name} compact /></div>
              <div className="mt-3 flex flex-wrap justify-end gap-1 border-t border-line pt-3">
                <Button size="sm" variant="ghost" icon={r.alertsEnabled ? <BellOff className="size-4" /> : <Bell className="size-4" />} onClick={() => toggleAlerts(r)}>{r.alertsEnabled ? 'Pause alerts' : 'Resume alerts'}</Button>
                <Button size="sm" variant="ghost" icon={<Pencil className="size-4" />} onClick={() => setDraft({ ...r, windowStart: r.windowStart.slice(0, 5), windowEnd: r.windowEnd.slice(0, 5) })}>Edit</Button>
                <Button size="sm" variant="ghost" className="text-danger" icon={<Trash2 className="size-4" />} loading={remove.isPending && remove.variables === r.id} onClick={() => remove.mutate(r.id)}>Delete</Button>
                <Button size="sm" icon={<Search className="size-4" />} onClick={() => navigate('/discover', { state: { origin: r.origin, destination: r.destination } })}>Search now</Button>
              </div>
            </li>
          ))}
        </ul>
      )}

      <Modal
        open={!!draft}
        onClose={() => setDraft(null)}
        title={draft?.id ? 'Edit saved route' : 'Save a route'}
        footer={<><Button variant="ghost" onClick={() => setDraft(null)}>Cancel</Button><Button loading={save.isPending} disabled={!!invalid} onClick={() => draft && save.mutate(draft)}>Save</Button></>}
      >
        {draft && (
          <div className="space-y-4">
            <TextInput label="Name" maxLength={80} placeholder="Home on Fridays" value={draft.label} onChange={(e) => setDraft({ ...draft, label: e.target.value })} />
            <PlacePicker label="From" value={draft.origin} onChange={(p) => setDraft({ ...draft, origin: p })} />
            <PlacePicker label="To" value={draft.destination} onChange={(p) => setDraft({ ...draft, destination: p })} />
            <fieldset>
              <legend className="label mb-1.5">Days</legend>
              <div className="flex flex-wrap gap-1.5">
                {DAYS.map((d, i) => {
                  const on = !!(draft.daysOfWeek & (1 << i))
                  return (
                    <button key={d} type="button" aria-pressed={on} onClick={() => setDraft({ ...draft, daysOfWeek: draft.daysOfWeek ^ (1 << i) })} className={cn('h-9 w-12 rounded-lg border text-[13px] font-semibold', on ? 'border-ink-900 bg-ink-900 text-paper' : 'border-line bg-card text-ink-600')}>
                      {d}
                    </button>
                  )
                })}
              </div>
            </fieldset>
            <div className="grid grid-cols-2 gap-3">
              <TextInput label="Between" type="time" value={draft.windowStart} onChange={(e) => setDraft({ ...draft, windowStart: e.target.value })} />
              <TextInput label="And" type="time" value={draft.windowEnd} error={draft.windowEnd <= draft.windowStart ? 'Must be after the start' : undefined} onChange={(e) => setDraft({ ...draft, windowEnd: e.target.value })} />
            </div>
            <Toggle label="Ride alerts" description="Notify me in the app and by email when a matching ride is posted." checked={draft.alertsEnabled} onChange={(v) => setDraft({ ...draft, alertsEnabled: v })} />
            {save.isError && <Notice tone="danger">{errorMessage(save.error)}</Notice>}
          </div>
        )}
      </Modal>
    </div>
  )
}
