import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, ArrowUpDown, Info } from 'lucide-react'
import { api, ApiError, errorMessage } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { istNowParts, istToIso, rupees, vehicleLabel } from '@/lib/format'
import { rideSchema, zodErrors, type FieldErrors } from '@/lib/schemas'
import type { Place, Preferences, RideDetail, VehicleType } from '@/lib/types'
import { PlacePicker } from '@/components/PlacePicker'
import { RouteMap } from '@/components/RouteMap'
import { Badge, Button, ErrorState, Notice, PageHeader, SelectInput, Spinner, TextArea, TextInput, Toggle } from '@/components/ui'
import { useToast } from '@/components/Toast'

interface Preview {
  distanceKm: number
  durationMin: number
  source: string
  route: [number, number][]
}

function istParts(iso: string) {
  const d = new Date(iso)
  return {
    date: new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(d),
    time: new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Kolkata', hour: '2-digit', minute: '2-digit', hour12: false }).format(d),
  }
}

export default function PostRide() {
  const { id } = useParams()
  const editing = !!id
  const { user } = useAuth()
  const navigate = useNavigate()
  const toast = useToast()
  const qc = useQueryClient()
  const start = istNowParts(120)

  const existing = useQuery({ queryKey: ['ride', id], queryFn: () => api<RideDetail>(`/rides/${id}`), enabled: editing })
  const prefs = useQuery({ queryKey: ['preferences'], queryFn: () => api<Preferences>('/users/me/preferences'), enabled: !editing })

  const [origin, setOrigin] = useState<Place | null>(null)
  const [destination, setDestination] = useState<Place | null>(null)
  const [form, setForm] = useState({
    date: start.date,
    time: start.time,
    flexibilityMinutes: '15',
    totalSeats: '3',
    vehicleType: 'CAB' as VehicleType,
    estimatedFare: '',
    notes: '',
    pickupNotes: '',
    womenOnly: false,
    luggageAllowed: true,
    noSmoking: true,
  })
  const [errors, setErrors] = useState<FieldErrors>({})
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const [preview, setPreview] = useState<Preview | null>(null)

  useEffect(() => {
    const d = existing.data
    if (!d) return
    const p = istParts(d.ride.departureTime)
    setOrigin(d.ride.origin)
    setDestination(d.ride.destination)
    setForm({
      date: p.date,
      time: p.time,
      flexibilityMinutes: String(d.ride.flexibilityMinutes),
      totalSeats: String(d.ride.totalSeats),
      vehicleType: d.ride.vehicleType,
      estimatedFare: String(d.ride.estimatedFare),
      notes: d.notes ?? '',
      pickupNotes: d.pickupNotes ?? '',
      womenOnly: d.ride.womenOnly,
      luggageAllowed: d.luggageAllowed,
      noSmoking: d.noSmoking,
    })
  }, [existing.data])

  useEffect(() => {
    if (prefs.data?.womenOnlyDefault && user?.gender === 'FEMALE') setForm((f) => ({ ...f, womenOnly: true }))
  }, [prefs.data, user?.gender])

  useEffect(() => {
    if (!origin || !destination) return setPreview(null)
    let cancelled = false
    api<Preview>('/places/route-preview', { body: { from: origin.location, to: destination.location } })
      .then((p) => !cancelled && setPreview(p))
      .catch(() => !cancelled && setPreview(null))
    return () => {
      cancelled = true
    }
  }, [origin, destination])

  const set = (k: keyof typeof form) => (e: { target: { value: string } }) => setForm({ ...form, [k]: e.target.value })
  const canWomenOnly = user?.gender === 'FEMALE'
  const locked = editing && ((existing.data?.participants?.length ?? 0) > 0 || (existing.data?.pendingRequestCount ?? 0) > 0)

  async function submit(e: FormEvent) {
    e.preventDefault()
    const parsed = rideSchema.safeParse({ ...form, origin, destination })
    if (!parsed.success) {
      setErrors(zodErrors(parsed.error))
      return
    }
    setErrors({})
    setError(null)
    setSaving(true)
    const v = parsed.data
    const body = {
      origin: v.origin,
      destination: v.destination,
      departureTime: istToIso(v.date, v.time),
      flexibilityMinutes: v.flexibilityMinutes,
      totalSeats: v.totalSeats,
      vehicleType: v.vehicleType,
      estimatedFare: v.estimatedFare,
      notes: v.notes?.trim() || undefined,
      pickupNotes: v.pickupNotes?.trim() || undefined,
      womenOnly: v.womenOnly,
      luggageAllowed: v.luggageAllowed,
      noSmoking: v.noSmoking,
    }
    try {
      if (editing) {
        const patch = locked ? { ...body, origin: undefined, destination: undefined } : body
        await api(`/rides/${id}`, { method: 'PATCH', body: patch })
        qc.invalidateQueries({ queryKey: ['ride', id] })
        qc.invalidateQueries({ queryKey: ['my-rides'] })
        toast('Ride updated. Riders have been notified.')
        navigate(`/rides/${id}`)
      } else {
        const res = await api<RideDetail>('/rides', { body })
        qc.invalidateQueries({ queryKey: ['my-rides'] })
        toast('Ride published. We’ll notify you when someone asks to join.')
        navigate(`/rides/${res.ride.id}`)
      }
    } catch (err) {
      if (err instanceof ApiError && err.fieldErrors) setErrors(err.fieldErrors)
      setError(errorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  if (editing && existing.isLoading) return <Spinner />
  if (editing && existing.isError) return <ErrorState message={errorMessage(existing.error)} />
  if (editing && existing.data && existing.data.viewerRole !== 'HOST')
    return <ErrorState message="Only the host can edit this ride." />

  const perPerson = preview && form.estimatedFare ? Math.round(Number(form.estimatedFare) / (Number(form.totalSeats) + 1)) : null

  return (
    <div className="mx-auto max-w-5xl">
      <PageHeader
        title={editing ? 'Edit ride' : 'Offer a ride'}
        subtitle={editing ? 'Riders are notified of any changes.' : 'Share a trip you’re already taking and split the cost.'}
        back={editing ? <Link to={`/rides/${id}`} className="mb-2 inline-flex items-center gap-1 text-[14px] text-ink-500 hover:text-ink-900"><ArrowLeft className="size-4" /> Back to ride</Link> : undefined}
      />
      <form onSubmit={submit} className="grid gap-6 lg:grid-cols-[1fr_380px]" noValidate>
        <div className="space-y-5">
          {error && <Notice tone="danger">{error}</Notice>}
          <section className="card space-y-4 p-5">
            <h2 className="text-lg font-semibold">Route</h2>
            {locked && <Notice tone="warn">The route can’t change once people have requested or joined. You can still change the time, seats and fare.</Notice>}
            <div className="grid gap-3 sm:grid-cols-[1fr_auto_1fr] sm:items-end">
              <PlacePicker label="Starting point" value={origin} onChange={locked ? () => {} : setOrigin} error={errors.origin} />
              <button type="button" disabled={locked} aria-label="Swap start and destination" onClick={() => { setOrigin(destination); setDestination(origin) }} className="mx-auto mb-1 rounded-full border border-line p-2 text-ink-500 hover:bg-paper-2 disabled:opacity-40">
                <ArrowUpDown className="size-4 sm:rotate-90" />
              </button>
              <PlacePicker label="Destination" value={destination} onChange={locked ? () => {} : setDestination} error={errors.destination} />
            </div>
            <TextInput label="Pickup instructions (optional)" maxLength={300} placeholder="Meet at the main gate bus stop" value={form.pickupNotes} onChange={set('pickupNotes')} />
          </section>

          <section className="card space-y-4 p-5">
            <h2 className="text-lg font-semibold">When</h2>
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
              <TextInput label="Date" type="date" min={istNowParts().date} value={form.date} error={errors.date} onChange={set('date')} />
              <TextInput label="Departure (IST)" type="time" value={form.time} error={errors.time} onChange={set('time')} />
              <SelectInput label="Flexible by" value={form.flexibilityMinutes} onChange={set('flexibilityMinutes')}>
                {[0, 10, 15, 20, 30, 45, 60].map((m) => <option key={m} value={m}>{m === 0 ? 'Not flexible' : `±${m} min`}</option>)}
              </SelectInput>
            </div>
          </section>

          <section className="card space-y-4 p-5">
            <h2 className="text-lg font-semibold">Seats and cost</h2>
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
              <SelectInput label="Vehicle" value={form.vehicleType} onChange={set('vehicleType')}>
                {Object.entries(vehicleLabel).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
              </SelectInput>
              <SelectInput label="Seats to share" value={form.totalSeats} error={errors.totalSeats} onChange={set('totalSeats')}>
                {[1, 2, 3, 4, 5, 6, 7].map((n) => <option key={n} value={n}>{n}</option>)}
              </SelectInput>
              <TextInput label="Total trip fare (₹)" type="number" inputMode="numeric" min={0} placeholder="e.g. 1100" value={form.estimatedFare} error={errors.estimatedFare} onChange={set('estimatedFare')} />
            </div>
            <p className="flex items-start gap-2 text-[13px] text-ink-500">
              <Info className="mt-0.5 size-4 shrink-0" />
              Enter what the whole trip costs you (cab quote, fuel and tolls). Each rider pays for the stretch they ride, and you share every stretch you’re on. Ride Finder doesn’t take a cut.
            </p>
          </section>

          <section className="card p-5">
            <h2 className="mb-2 text-lg font-semibold">Preferences</h2>
            <Toggle
              label="Women only"
              description={canWomenOnly ? 'Only women can see and join this ride.' : 'Available to hosts who have set their gender as woman in Settings.'}
              checked={form.womenOnly}
              disabled={!canWomenOnly}
              onChange={(v) => setForm({ ...form, womenOnly: v })}
            />
            <Toggle label="Luggage welcome" checked={form.luggageAllowed} onChange={(v) => setForm({ ...form, luggageAllowed: v })} />
            <Toggle label="No smoking" checked={form.noSmoking} onChange={(v) => setForm({ ...form, noSmoking: v })} />
            <div className="mt-3">
              <TextArea label="Notes for riders (optional)" maxLength={500} placeholder="Two cabin bags fit. I’ll book an Uber XL." value={form.notes} onChange={set('notes')} />
            </div>
          </section>
        </div>

        <aside className="space-y-4 lg:sticky lg:top-24 lg:self-start">
          {preview && origin && destination ? (
            <>
              <RouteMap
                className="h-64"
                lines={[{ points: preview.route, kind: 'host' }]}
                points={[
                  { at: origin.location, label: origin.name, kind: 'start' },
                  { at: destination.location, label: destination.name, kind: 'end' },
                ]}
              />
              <div className="card space-y-2 p-4 text-[14px]">
                <div className="flex justify-between"><span className="text-ink-500">Distance</span><strong>{preview.distanceKm} km</strong></div>
                <div className="flex justify-between"><span className="text-ink-500">Drive time</span><strong>~{preview.durationMin} min</strong></div>
                {perPerson !== null && (
                  <div className="flex justify-between"><span className="text-ink-500">If every seat fills, full-route share</span><strong>{rupees(perPerson)}</strong></div>
                )}
                {preview.source === 'ESTIMATE' && <Badge tone="warn">Estimated: road routing unavailable</Badge>}
              </div>
            </>
          ) : (
            <div className="card flex h-64 items-center justify-center p-6 text-center text-[14px] text-ink-500">Pick a start and destination to preview the route.</div>
          )}
          <Button type="submit" block size="lg" loading={saving}>{editing ? 'Save changes' : 'Publish ride'}</Button>
          <p className="text-center text-[12px] text-ink-500">By publishing you confirm you’re making this trip anyway and are sharing costs, not running a taxi service.</p>
        </aside>
      </form>
    </div>
  )
}
