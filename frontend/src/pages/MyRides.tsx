import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { Car } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import type { MyRides as MyRidesData } from '@/lib/types'
import { RideCard } from '@/components/RideCard'
import { Badge, Button, EmptyState, ErrorState, PageHeader, Skeleton, cn } from '@/components/ui'

type Tab = 'upcoming' | 'requests' | 'past'

export default function MyRides() {
  const [tab, setTab] = useState<Tab>('upcoming')
  const q = useQuery({ queryKey: ['my-rides'], queryFn: () => api<MyRidesData>('/rides/mine') })
  const activeStatus = (s: string) => ['OPEN', 'FULL', 'IN_PROGRESS'].includes(s)

  const hostingUpcoming = q.data?.hosting.filter((r) => activeStatus(r.status)) ?? []
  const joinedUpcoming = q.data?.joined.filter((j) => activeStatus(j.ride.status) && j.participantStatus === 'CONFIRMED') ?? []
  const past = [
    ...(q.data?.hosting.filter((r) => !activeStatus(r.status)).map((r) => ({ ride: r, role: 'Hosted' })) ?? []),
    ...(q.data?.joined.filter((j) => !activeStatus(j.ride.status) || j.participantStatus !== 'CONFIRMED').map((j) => ({ ride: j.ride, role: j.participantStatus === 'LEFT' ? 'Left' : 'Joined' })) ?? []),
  ].sort((a, b) => b.ride.departureTime.localeCompare(a.ride.departureTime))
  const requests = q.data?.requests ?? []

  const tabs: { key: Tab; label: string; count?: number }[] = [
    { key: 'upcoming', label: 'Upcoming', count: hostingUpcoming.length + joinedUpcoming.length },
    { key: 'requests', label: 'My requests', count: requests.filter((r) => r.status === 'PENDING').length },
    { key: 'past', label: 'Past' },
  ]

  return (
    <div>
      <PageHeader title="My rides" action={<Link to="/rides/new"><Button size="sm">Offer a ride</Button></Link>} />
      <div role="tablist" className="mb-5 flex gap-1 overflow-x-auto border-b border-line">
        {tabs.map((t) => (
          <button key={t.key} role="tab" aria-selected={tab === t.key} onClick={() => setTab(t.key)} className={cn('-mb-px flex items-center gap-2 border-b-2 px-3 py-2.5 text-[15px] font-semibold', tab === t.key ? 'border-ink-900 text-ink-900' : 'border-transparent text-ink-500 hover:text-ink-800')}>
            {t.label}
            {!!t.count && <span className="rounded-full bg-ink-900 px-2 text-[12px] text-paper">{t.count}</span>}
          </button>
        ))}
      </div>
      {q.isLoading ? (
        <div className="grid gap-3 md:grid-cols-2"><Skeleton className="h-44" /><Skeleton className="h-44" /></div>
      ) : q.isError ? (
        <ErrorState message={errorMessage(q.error)} onRetry={() => q.refetch()} />
      ) : tab === 'upcoming' ? (
        hostingUpcoming.length + joinedUpcoming.length === 0 ? (
          <div className="card"><EmptyState icon={<Car className="size-6" />} title="Nothing coming up" body="Rides you host or join appear here." action={<Link to="/discover"><Button>Find a ride</Button></Link>} /></div>
        ) : (
          <div className="space-y-6">
            {hostingUpcoming.length > 0 && (
              <section>
                <h2 className="mb-3 text-[15px] font-semibold text-ink-600">Hosting</h2>
                <div className="grid gap-3 md:grid-cols-2">{hostingUpcoming.map((r) => <RideCard key={r.id} ride={r} />)}</div>
              </section>
            )}
            {joinedUpcoming.length > 0 && (
              <section>
                <h2 className="mb-3 text-[15px] font-semibold text-ink-600">Riding along</h2>
                <div className="grid gap-3 md:grid-cols-2">
                  {joinedUpcoming.map((j) => <RideCard key={j.ride.id} ride={j.ride} extra={<p className="mt-3 text-[13px] text-ink-500">You: {j.pickupName} → {j.dropoffName}</p>} />)}
                </div>
              </section>
            )}
          </div>
        )
      ) : tab === 'requests' ? (
        requests.length === 0 ? (
          <div className="card"><EmptyState icon={<Car className="size-6" />} title="No requests" body="Requests you send to hosts appear here." /></div>
        ) : (
          <div className="grid gap-3 md:grid-cols-2">
            {requests.map((r) => (
              <RideCard
                key={r.requestId}
                ride={r.ride}
                extra={
                  <div className="mt-3 flex items-center justify-between text-[13px]">
                    <span className="truncate text-ink-500">You: {r.pickupName} → {r.dropoffName}</span>
                    <Badge tone={r.status === 'PENDING' ? 'warn' : r.status === 'ACCEPTED' ? 'ok' : r.status === 'REJECTED' ? 'danger' : 'neutral'}>{r.status.toLowerCase()}</Badge>
                  </div>
                }
              />
            ))}
          </div>
        )
      ) : past.length === 0 ? (
        <div className="card"><EmptyState icon={<Car className="size-6" />} title="No past rides yet" /></div>
      ) : (
        <div className="grid gap-3 md:grid-cols-2">
          {past.map(({ ride, role }) => <RideCard key={ride.id + role} ride={ride} extra={<div className="mt-3"><Badge>{role}</Badge></div>} />)}
        </div>
      )}
    </div>
  )
}
