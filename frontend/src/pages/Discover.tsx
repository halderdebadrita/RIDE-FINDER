import { useEffect, useMemo, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useMutation, useQuery } from '@tanstack/react-query'
import { ArrowUpDown, Info, Route as RouteIcon, Search, SlidersHorizontal, Venus } from 'lucide-react'
import { api, ApiError, errorMessage } from '@/lib/api'
import { formatDay, formatTime, istNowParts, istToIso, rupees, vehicleLabel } from '@/lib/format'
import type { Match, Page, Place, RideSummary, SearchResponse, VehicleType } from '@/lib/types'
import { PlacePicker } from '@/components/PlacePicker'
import { RideCard, RouteLine } from '@/components/RideCard'
import { RouteMap } from '@/components/RouteMap'
import { Avatar, Badge, Button, EmptyState, ErrorState, Modal, Notice, SelectInput, Skeleton, Stars, TextArea, TextInput, Toggle, VerifiedBadge, cn } from '@/components/ui'
import { useToast } from '@/components/Toast'

type Sort = 'BEST_MATCH' | 'DEPARTURE' | 'CHEAPEST' | 'LEAST_DETOUR'

export default function Discover() {
  const location = useLocation()
  const initial = (location.state ?? {}) as { origin?: Place | null; destination?: Place | null }
  const start = istNowParts(30)
  const [tab, setTab] = useState<'match' | 'browse'>('match')
  const [origin, setOrigin] = useState<Place | null>(initial.origin ?? null)
  const [destination, setDestination] = useState<Place | null>(initial.destination ?? null)
  const [date, setDate] = useState(start.date)
  const [time, setTime] = useState(start.time)
  const [flex, setFlex] = useState(30)
  const [vehicle, setVehicle] = useState<VehicleType | ''>('')
  const [womenOnly, setWomenOnly] = useState(false)
  const [sortBy, setSortBy] = useState<Sort>('BEST_MATCH')
  const [showFilters, setShowFilters] = useState(false)
  const [selected, setSelected] = useState<Match | null>(null)
  const [joining, setJoining] = useState<Match | null>(null)

  // The places a search ran with are kept with the result, so editing the form never breaks the results view.
  const searchMut = useMutation({
    mutationFn: (q: { origin: Place; destination: Place }) =>
      api<SearchResponse>('/matches/search', {
        body: {
          origin: q.origin,
          destination: q.destination,
          departureTime: istToIso(date, time),
          flexibilityMinutes: flex,
          vehiclePreference: vehicle || undefined,
          womenOnly: womenOnly || undefined,
          sortBy,
        },
      }),
    onSuccess: (res) => setSelected(res.matches[0] ?? null),
  })

  function runSearch() {
    if (origin && destination) searchMut.mutate({ origin, destination })
  }

  // Auto-run when arriving from the dashboard or a saved route.
  useEffect(() => {
    if (initial.origin && initial.destination) searchMut.mutate({ origin: initial.origin, destination: initial.destination })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const canSearch = !!origin && !!destination && !!date && !!time
  const res = searchMut.data
  const searched = searchMut.variables

  return (
    <div>
      <div className="mb-5 flex items-end justify-between gap-3">
        <div>
          <h1 className="text-[26px] font-semibold sm:text-3xl">Find a ride</h1>
          <p className="mt-1 text-[15px] text-ink-500">We look for rides whose route passes near your start and end, not only exact matches.</p>
        </div>
      </div>
      <div role="tablist" aria-label="Search mode" className="mb-5 inline-flex rounded-xl bg-paper-2 p-1">
        {(['match', 'browse'] as const).map((t) => (
          <button key={t} role="tab" aria-selected={tab === t} onClick={() => setTab(t)} className={cn('rounded-lg px-4 py-2 text-[14px] font-semibold', tab === t ? 'bg-card shadow-sm' : 'text-ink-500')}>
            {t === 'match' ? 'Match my trip' : 'Browse all rides'}
          </button>
        ))}
      </div>

      {tab === 'browse' ? (
        <BrowseRides />
      ) : (
        <>
          <form
            className="card space-y-4 p-4"
            onSubmit={(e) => {
              e.preventDefault()
              if (canSearch) runSearch()
            }}
          >
            <div className="grid gap-3 sm:grid-cols-[1fr_auto_1fr] sm:items-end">
              <PlacePicker label="From" value={origin} onChange={setOrigin} />
              <button type="button" aria-label="Swap from and to" onClick={() => { setOrigin(destination); setDestination(origin) }} className="mx-auto mb-1 rounded-full border border-line p-2 text-ink-500 hover:bg-paper-2">
                <ArrowUpDown className="size-4 sm:rotate-90" />
              </button>
              <PlacePicker label="To" value={destination} onChange={setDestination} />
            </div>
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
              <TextInput label="Date" type="date" min={istNowParts().date} value={date} onChange={(e) => setDate(e.target.value)} />
              <TextInput label="Leave around" type="time" value={time} onChange={(e) => setTime(e.target.value)} />
              <SelectInput label="I’m flexible by" value={flex} onChange={(e) => setFlex(Number(e.target.value))}>
                {[0, 15, 30, 45, 60, 90, 120].map((m) => <option key={m} value={m}>{m === 0 ? 'Exact time' : `±${m} min`}</option>)}
              </SelectInput>
              <SelectInput label="Sort by" value={sortBy} onChange={(e) => setSortBy(e.target.value as Sort)}>
                <option value="BEST_MATCH">Best match</option>
                <option value="DEPARTURE">Closest time</option>
                <option value="CHEAPEST">Lowest cost</option>
                <option value="LEAST_DETOUR">Least detour</option>
              </SelectInput>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-3">
              <button type="button" onClick={() => setShowFilters((s) => !s)} className="inline-flex items-center gap-1.5 text-[14px] font-medium text-ink-600 hover:text-ink-900" aria-expanded={showFilters}>
                <SlidersHorizontal className="size-4" /> More filters
              </button>
              <Button type="submit" icon={<Search className="size-4" />} loading={searchMut.isPending} disabled={!canSearch}>Search</Button>
            </div>
            {showFilters && (
              <div className="grid gap-3 border-t border-line pt-3 sm:grid-cols-2">
                <SelectInput label="Vehicle" value={vehicle} onChange={(e) => setVehicle(e.target.value as VehicleType | '')}>
                  <option value="">Any</option>
                  {Object.entries(vehicleLabel).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
                </SelectInput>
                <Toggle label="Women-only rides" description="Only shown if you’re eligible" checked={womenOnly} onChange={setWomenOnly} />
              </div>
            )}
          </form>

          <div className="mt-6">
            {searchMut.isPending && <div className="space-y-3"><Skeleton className="h-36" /><Skeleton className="h-36" /></div>}
            {searchMut.isError && <ErrorState message={errorMessage(searchMut.error)} onRetry={runSearch} />}
            {!res && !searchMut.isPending && !searchMut.isError && (
              <div className="card">
                <EmptyState icon={<RouteIcon className="size-6" />} title="Tell us your trip" body="Pick where you’re starting and where you’re going. We’ll rank rides by how much of your route they share." />
              </div>
            )}
            {res && (
              <>
                <div className="mb-3 flex flex-wrap items-center gap-x-4 gap-y-1 text-[14px] text-ink-500">
                  <span><strong className="text-ink-900">{res.matches.length}</strong> {res.matches.length === 1 ? 'match' : 'matches'}</span>
                  <span>Your trip: {res.yourRouteKm} km · ~{res.yourRouteMinutes} min</span>
                  {res.routeSource === 'ESTIMATE' && <Badge tone="warn">Distances estimated</Badge>}
                </div>
                {res.notes.map((n) => <div key={n} className="mb-2"><Notice>{n}</Notice></div>)}
                {res.matches.length === 0 ? (
                  <div className="card">
                    <EmptyState
                      icon={<Search className="size-6" />}
                      title="No overlapping rides yet"
                      body="Try a wider time window, or post your own ride so others heading your way can join."
                      action={
                        <div className="flex flex-wrap justify-center gap-2">
                          <Link to="/rides/new"><Button>Offer this ride</Button></Link>
                          <Link to="/saved-routes" state={searched}><Button variant="secondary">Get alerts</Button></Link>
                        </div>
                      }
                    />
                  </div>
                ) : (
                  <div className="grid gap-5 lg:grid-cols-[1fr_420px]">
                    <div className="space-y-3">
                      {res.matches.map((m) => (
                        <MatchCard key={m.ride.id} match={m} active={selected?.ride.id === m.ride.id} onSelect={() => setSelected(m)} onJoin={() => setJoining(m)} />
                      ))}
                    </div>
                    {selected && searched && (
                      <div className="lg:sticky lg:top-24 lg:self-start">
                        <RouteMap
                          className="h-72 lg:h-[420px]"
                          lines={[
                            { points: selected.route, kind: 'host' },
                            { points: res.yourRoute, kind: 'rider' },
                          ]}
                          points={[
                            { at: selected.ride.origin.location, label: `Host start: ${selected.ride.origin.name}`, kind: 'start' },
                            { at: selected.ride.destination.location, label: `Host end: ${selected.ride.destination.name}`, kind: 'end' },
                            { at: searched.origin.location, label: `You: ${searched.origin.name}`, kind: 'pickup' },
                            { at: searched.destination.location, label: `You: ${searched.destination.name}`, kind: 'drop' },
                            { at: selected.meetPoint, label: 'Closest point on route to your start', kind: 'meet' },
                            { at: selected.leavePoint, label: 'Closest point on route to your end', kind: 'meet' },
                          ]}
                        />
                        <p className="mt-2 flex items-start gap-1.5 text-[12px] text-ink-500">
                          <Info className="mt-0.5 size-3.5 shrink-0" />
                          Solid line: host’s route. Dashed: your trip. Green dots: your start and end.
                        </p>
                      </div>
                    )}
                  </div>
                )}
              </>
            )}
          </div>
        </>
      )}
      {joining && searched && <JoinModal match={joining} pickup={searched.origin} dropoff={searched.destination} onClose={() => setJoining(null)} />}
    </div>
  )
}

const compatTone = { EXCELLENT: 'signal', GOOD: 'ok', FAIR: 'warn', WEAK: 'neutral' } as const

function MatchCard({ match: m, active, onSelect, onJoin }: { match: Match; active: boolean; onSelect: () => void; onJoin: () => void }) {
  const r = m.ride
  return (
    <article className={cn('card overflow-hidden transition', active && 'ring-2 ring-ink-900')} aria-label={`Ride by ${r.host.fullName}, match score ${m.score}`}>
      <button onClick={onSelect} className="block w-full p-4 text-left">
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0 flex-1">
            <p className="text-[14px] font-semibold">
              {formatDay(r.departureTime)}, {formatTime(r.departureTime)}
              <span className="ml-2 font-normal text-ink-500">
                {m.departureDiffMinutes === 0 ? 'at your time' : `${Math.abs(m.departureDiffMinutes)} min ${m.departureDiffMinutes > 0 ? 'after' : 'before'} you`}
              </span>
            </p>
            <div className="mt-3"><RouteLine from={r.origin.name} to={r.destination.name} compact /></div>
          </div>
          <div className="shrink-0 text-center">
            <div className="flex size-14 flex-col items-center justify-center rounded-2xl bg-ink-900 text-paper">
              <span className="font-display text-xl font-semibold leading-none text-signal-400">{m.score}</span>
              <span className="text-[10px] text-ink-300">score</span>
            </div>
            <Badge tone={compatTone[m.compatibility]} className="mt-1.5">{m.compatibility.toLowerCase()}</Badge>
          </div>
        </div>
        <dl className="mt-4 grid grid-cols-3 gap-2 rounded-xl bg-paper-2 p-3 text-center">
          <div><dt className="text-[11px] text-ink-500">Shared</dt><dd className="text-[14px] font-semibold">{m.sharedDistanceKm} km</dd></div>
          <div><dt className="text-[11px] text-ink-500">Detour</dt><dd className="text-[14px] font-semibold">{m.detourSource === 'NOT_COMPUTED' ? '–' : `+${m.detourKm} km`}</dd></div>
          <div><dt className="text-[11px] text-ink-500">Your share</dt><dd className="text-[14px] font-semibold">~{rupees(m.estimatedContribution)}</dd></div>
        </dl>
        <ul className="mt-3 space-y-1 text-[13px] text-ink-600">
          {m.reasons.slice(0, 4).map((reason) => (
            <li key={reason} className="flex gap-2"><span className="mt-1.5 size-1.5 shrink-0 rounded-full bg-signal-500" />{reason}</li>
          ))}
        </ul>
      </button>
      <div className="flex items-center justify-between gap-3 border-t border-line px-4 py-3">
        <Link to={`/users/${r.host.id}`} className="flex min-w-0 items-center gap-2 hover:underline">
          <Avatar name={r.host.fullName} url={r.host.avatarUrl} size={28} />
          <span className="truncate text-[14px] font-medium">{r.host.fullName}</span>
          <VerifiedBadge level={r.host.verificationLevel} compact />
          <Stars value={r.host.rating} />
          {r.womenOnly && <Venus className="size-4 text-ink-700" aria-label="Women only" />}
        </Link>
        <div className="flex shrink-0 gap-2">
          <Link to={`/rides/${r.id}`}><Button variant="secondary" size="sm">Details</Button></Link>
          <Button size="sm" onClick={onJoin}>Request</Button>
        </div>
      </div>
    </article>
  )
}

export function JoinModal({ match, pickup, dropoff, onClose }: { match: Match; pickup: Place; dropoff: Place; onClose: () => void }) {
  const toast = useToast()
  const navigate = useNavigate()
  const [message, setMessage] = useState('')
  const mut = useMutation({
    mutationFn: () => api(`/rides/${match.ride.id}/requests`, { body: { pickup, dropoff, message: message.trim() || undefined } }),
    onSuccess: () => {
      toast('Request sent. We’ll let you know when the host responds.')
      navigate(`/rides/${match.ride.id}`)
    },
  })
  return (
    <Modal
      open
      onClose={onClose}
      title="Request to join"
      footer={
        <>
          <Button variant="ghost" onClick={onClose}>Cancel</Button>
          <Button loading={mut.isPending} onClick={() => mut.mutate()}>Send request</Button>
        </>
      }
    >
      <div className="space-y-4">
        <div className="rounded-xl bg-paper-2 p-3"><RouteLine from={pickup.name} to={dropoff.name} compact /></div>
        <p className="text-[14px] text-ink-600">
          {match.ride.host.fullName.split(' ')[0]} will see where you’d join and leave. Estimated share: <strong>~{rupees(match.estimatedContribution)}</strong>, final split is shown once you’re confirmed.
        </p>
        <TextArea label="Message to host (optional)" maxLength={300} placeholder="Hi! I can meet at the Estancia main gate." value={message} onChange={(e) => setMessage(e.target.value)} />
        {mut.isError && <Notice tone="danger">{mut.error instanceof ApiError ? mut.error.message : 'Couldn’t send your request.'}</Notice>}
      </div>
    </Modal>
  )
}

function BrowseRides() {
  const [page, setPage] = useState(0)
  const [vehicle, setVehicle] = useState('')
  const [date, setDate] = useState('')
  const range = useMemo(() => {
    if (!date) return ''
    const from = new Date(`${date}T00:00:00+05:30`).toISOString()
    const to = new Date(`${date}T23:59:59+05:30`).toISOString()
    return `&from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`
  }, [date])
  const q = useQuery({
    queryKey: ['rides', 'browse', page, vehicle, date],
    queryFn: () => api<Page<RideSummary>>(`/rides?page=${page}&size=12${vehicle ? `&vehicle=${vehicle}` : ''}${range}`),
  })
  return (
    <div>
      <div className="mb-4 flex flex-wrap gap-3">
        <div className="w-44"><TextInput label="Date" type="date" value={date} onChange={(e) => { setDate(e.target.value); setPage(0) }} /></div>
        <div className="w-44">
          <SelectInput label="Vehicle" value={vehicle} onChange={(e) => { setVehicle(e.target.value); setPage(0) }}>
            <option value="">Any</option>
            {Object.entries(vehicleLabel).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </SelectInput>
        </div>
      </div>
      {q.isLoading ? (
        <div className="grid gap-3 md:grid-cols-2"><Skeleton className="h-44" /><Skeleton className="h-44" /></div>
      ) : q.isError ? (
        <ErrorState message={errorMessage(q.error)} onRetry={() => q.refetch()} />
      ) : q.data!.items.length === 0 ? (
        <div className="card"><EmptyState icon={<Search className="size-6" />} title="No open rides" body="Nothing matches these filters right now." /></div>
      ) : (
        <>
          <div className="grid gap-3 md:grid-cols-2">{q.data!.items.map((r) => <RideCard key={r.id} ride={r} />)}</div>
          {q.data!.totalPages > 1 && (
            <div className="mt-5 flex items-center justify-center gap-3">
              <Button variant="secondary" size="sm" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Previous</Button>
              <span className="text-[14px] text-ink-500">Page {page + 1} of {q.data!.totalPages}</span>
              <Button variant="secondary" size="sm" disabled={page + 1 >= q.data!.totalPages} onClick={() => setPage((p) => p + 1)}>Next</Button>
            </div>
          )}
        </>
      )}
    </div>
  )
}
