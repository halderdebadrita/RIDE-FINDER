import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { ArrowRight, ArrowUpDown, Bookmark, Inbox, Plus, Search } from 'lucide-react'
import { api } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { formatDay, formatTime, relativeTime } from '@/lib/format'
import type { MyRides, Notification, Page, Place, SavedRoute } from '@/lib/types'
import { PlacePicker } from '@/components/PlacePicker'
import { RideCard } from '@/components/RideCard'
import { Badge, Button, EmptyState, ErrorState, Skeleton } from '@/components/ui'

export default function Dashboard() {
  const { user } = useAuth()
  const navigate = useNavigate()
  const [origin, setOrigin] = useState<Place | null>(null)
  const [destination, setDestination] = useState<Place | null>(null)

  const mine = useQuery({ queryKey: ['my-rides'], queryFn: () => api<MyRides>('/rides/mine') })
  const saved = useQuery({ queryKey: ['saved-routes'], queryFn: () => api<SavedRoute[]>('/saved-routes') })
  const notes = useQuery({ queryKey: ['notifications', 'list', 'preview'], queryFn: () => api<Page<Notification>>('/notifications?size=4') })

  const now = Date.now()
  const upcoming = [
    ...(mine.data?.hosting ?? []).map((r) => ({ ride: r, role: 'Hosting' })),
    ...(mine.data?.joined ?? []).map((j) => ({ ride: j.ride, role: 'Joined' })),
  ]
    .filter((x) => ['OPEN', 'FULL', 'IN_PROGRESS'].includes(x.ride.status) && new Date(x.ride.departureTime).getTime() > now - 3 * 3600_000)
    .sort((a, b) => a.ride.departureTime.localeCompare(b.ride.departureTime))
  const pending = (mine.data?.requests ?? []).filter((r) => r.status === 'PENDING')

  function search() {
    navigate('/discover', { state: { origin, destination } })
  }

  const hour = Number(new Intl.DateTimeFormat('en-GB', { hour: 'numeric', hour12: false, timeZone: 'Asia/Kolkata' }).format(new Date()))
  const greeting = hour < 12 ? 'Good morning' : hour < 17 ? 'Good afternoon' : 'Good evening'

  return (
    <div className="space-y-8">
      <section className="dark-surface relative overflow-hidden rounded-3xl bg-ink-900 p-5 text-paper sm:p-7">
        <p className="text-[15px] text-ink-300">{greeting}, {user?.fullName.split(' ')[0]}</p>
        <h1 className="mt-1 text-[28px] font-semibold leading-tight sm:text-4xl">Where are you headed?</h1>
        <div className="mt-5 grid gap-3 rounded-2xl bg-card p-3 text-ink-900 sm:grid-cols-[1fr_auto_1fr_auto] sm:items-end">
          <PlacePicker label="From" value={origin} onChange={setOrigin} placeholder="SRM main gate, Estancia…" />
          <button type="button" aria-label="Swap from and to" onClick={() => { setOrigin(destination); setDestination(origin) }} className="mx-auto mb-1 rounded-full border border-line p-2 text-ink-500 hover:bg-paper-2">
            <ArrowUpDown className="size-4 sm:rotate-90" />
          </button>
          <PlacePicker label="To" value={destination} onChange={setDestination} placeholder="Airport, Guindy, Central…" />
          <Button icon={<Search className="size-4" />} onClick={search} disabled={!origin || !destination}>Find rides</Button>
        </div>
        <div className="mt-4 flex flex-wrap gap-2">
          <Link to="/rides/new" className="chip bg-signal-400 py-1.5 text-ink-950 hover:bg-signal-300"><Plus className="size-3.5" /> Offer a ride</Link>
          <Link to="/discover" className="chip bg-white/10 py-1.5 text-paper hover:bg-white/15">Browse all rides</Link>
        </div>
      </section>

      <div className="grid gap-8 lg:grid-cols-[1.5fr_1fr]">
        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-xl font-semibold">Upcoming trips</h2>
            <Link to="/my-rides" className="text-[14px] font-medium text-ink-600 hover:text-ink-900">All my rides</Link>
          </div>
          {mine.isLoading ? (
            <div className="space-y-3"><Skeleton className="h-40" /><Skeleton className="h-40" /></div>
          ) : mine.isError ? (
            <ErrorState message="Couldn’t load your rides." onRetry={() => mine.refetch()} />
          ) : upcoming.length === 0 ? (
            <div className="card">
              <EmptyState icon={<Search className="size-6" />} title="No upcoming trips" body="Search for a ride going your way, or offer seats on a trip you’re already taking." action={<Link to="/discover"><Button>Find a ride</Button></Link>} />
            </div>
          ) : (
            <div className="space-y-3">
              {upcoming.slice(0, 4).map(({ ride, role }) => (
                <RideCard key={ride.id} ride={ride} extra={<div className="mt-3"><Badge tone={role === 'Hosting' ? 'dark' : 'signal'}>{role}</Badge></div>} />
              ))}
            </div>
          )}
          {pending.length > 0 && (
            <div className="card mt-4 p-4">
              <h3 className="text-[15px] font-semibold">Waiting for a host</h3>
              <ul className="mt-2 divide-y divide-line">
                {pending.map((r) => (
                  <li key={r.requestId}>
                    <Link to={`/rides/${r.ride.id}`} className="flex items-center justify-between gap-3 py-2.5 text-[14px] hover:text-ink-600">
                      <span className="truncate">{r.pickupName} → {r.dropoffName}</span>
                      <span className="shrink-0 text-ink-500">{formatDay(r.ride.departureTime)} {formatTime(r.ride.departureTime)}</span>
                    </Link>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </section>

        <aside className="space-y-8">
          <section>
            <div className="mb-3 flex items-center justify-between">
              <h2 className="text-xl font-semibold">Saved routes</h2>
              <Link to="/saved-routes" className="text-[14px] font-medium text-ink-600 hover:text-ink-900">Manage</Link>
            </div>
            <div className="card divide-y divide-line">
              {saved.isLoading && <Skeleton className="m-4 h-12" />}
              {saved.data?.length === 0 && (
                <div className="flex items-center gap-3 p-4 text-[14px] text-ink-500">
                  <Bookmark className="size-5 shrink-0" />
                  <span>Save trips you take often and we’ll alert you when a matching ride is posted.</span>
                </div>
              )}
              {saved.data?.slice(0, 4).map((r) => (
                <button key={r.id} onClick={() => navigate('/discover', { state: { origin: r.origin, destination: r.destination } })} className="flex w-full items-center justify-between gap-3 p-4 text-left hover:bg-paper-2">
                  <span className="min-w-0">
                    <span className="block truncate text-[15px] font-medium">{r.label}</span>
                    <span className="block truncate text-[13px] text-ink-500">{r.origin.name} → {r.destination.name}</span>
                  </span>
                  <ArrowRight className="size-4 shrink-0 text-ink-400" />
                </button>
              ))}
            </div>
          </section>
          <section>
            <div className="mb-3 flex items-center justify-between">
              <h2 className="text-xl font-semibold">Latest updates</h2>
              <Link to="/notifications" className="text-[14px] font-medium text-ink-600 hover:text-ink-900">See all</Link>
            </div>
            <div className="card divide-y divide-line">
              {notes.isLoading && <Skeleton className="m-4 h-12" />}
              {notes.data?.items.length === 0 && (
                <div className="flex items-center gap-3 p-4 text-[14px] text-ink-500"><Inbox className="size-5" /> You’re all caught up.</div>
              )}
              {notes.data?.items.map((n) => (
                <Link key={n.id} to={n.link ?? '/notifications'} className="block p-4 hover:bg-paper-2">
                  <p className="flex items-center gap-2 text-[14px] font-medium">
                    {!n.read && <span className="size-2 rounded-full bg-signal-500" aria-label="Unread" />}
                    {n.title}
                  </p>
                  <p className="mt-0.5 line-clamp-2 text-[13px] text-ink-500">{n.body}</p>
                  <p className="mt-1 text-[12px] text-ink-400">{relativeTime(n.createdAt)}</p>
                </Link>
              ))}
            </div>
          </section>
        </aside>
      </div>
    </div>
  )
}
