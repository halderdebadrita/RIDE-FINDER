import { useParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { AlertTriangle, Phone } from 'lucide-react'
import { api } from '@/lib/api'
import { formatDateTime, statusLabel, vehicleLabel } from '@/lib/format'
import type { PublicTrip as Trip } from '@/lib/types'
import { Logo } from '@/components/Logo'
import { RouteLine } from '@/components/RideCard'
import { RouteMap } from '@/components/RouteMap'
import { Badge, Spinner } from '@/components/ui'

export default function PublicTrip() {
  const { token } = useParams()
  const q = useQuery({ queryKey: ['public-trip', token], queryFn: () => api<Trip>(`/public/trips/${token}`, { auth: false }), retry: false, refetchInterval: 60_000 })
  return (
    <div className="min-h-dvh">
      <header className="dark-surface bg-ink-900 px-5 py-4"><Logo light /></header>
      <main className="mx-auto max-w-2xl px-5 py-6">
        {q.isLoading ? (
          <Spinner label="Loading trip" />
        ) : q.isError ? (
          <div className="card p-8 text-center">
            <AlertTriangle className="mx-auto size-6 text-warn" />
            <h1 className="mt-3 text-xl font-semibold">This link isn’t active</h1>
            <p className="mt-1 text-[15px] text-ink-500">It may have expired or been revoked by the person who shared it.</p>
          </div>
        ) : (
          <TripView trip={q.data!} />
        )}
      </main>
    </div>
  )
}

function TripView({ trip: t }: { trip: Trip }) {
  return (
    <div className="space-y-4">
      <div>
        <p className="text-[14px] text-ink-500">{t.sharedBy} shared this trip with you</p>
        <h1 className="mt-1 text-2xl font-semibold">{formatDateTime(t.departureTime)}</h1>
        <div className="mt-2 flex flex-wrap gap-2">
          <Badge tone={t.status === 'IN_PROGRESS' ? 'signal' : t.status === 'CANCELLED' ? 'danger' : 'neutral'}>{statusLabel[t.status]}</Badge>
          <Badge>{vehicleLabel[t.vehicleType]}</Badge>
        </div>
      </div>
      <div className="card p-4"><RouteLine from={t.origin.name} to={t.destination.name} /></div>
      <RouteMap className="h-72" lines={[{ points: t.route, kind: 'host' }]} points={[{ at: t.origin.location, label: t.origin.name, kind: 'start' }, { at: t.destination.location, label: t.destination.name, kind: 'end' }]} />
      <div className="card space-y-2 p-4 text-[15px]">
        <p><span className="text-ink-500">Host: </span>{t.hostFirstName} {t.hostVerification !== 'UNVERIFIED' && <span className="text-ink-500">(verified SRM student)</span>}</p>
        {t.companions && t.companions.length > 0 && <p><span className="text-ink-500">Riding with: </span>{t.companions.join(', ')}</p>}
        {t.startedAt && <p><span className="text-ink-500">Started: </span>{formatDateTime(t.startedAt)}</p>}
        {t.completedAt && <p><span className="text-ink-500">Completed: </span>{formatDateTime(t.completedAt)}</p>}
      </div>
      {t.emergencyContacts && t.emergencyContacts.length > 0 && (
        <div className="card p-4">
          <p className="mb-2 font-semibold">Emergency contacts</p>
          <ul className="space-y-2">
            {t.emergencyContacts.map((c) => (
              <li key={c.phone} className="flex items-center justify-between text-[15px]">
                <span>{c.name}{c.relationship && <span className="text-ink-500"> · {c.relationship}</span>}</span>
                <a href={`tel:${c.phone.replace(/\s/g, '')}`} className="chip bg-ink-900 px-3 py-1.5 text-paper"><Phone className="size-3.5" /> {c.phone}</a>
              </li>
            ))}
          </ul>
        </div>
      )}
      <div className="rounded-xl bg-warn-soft p-4 text-[14px] text-warn">
        <p>{t.disclaimer}</p>
        <p className="mt-1">This link expires {formatDateTime(t.linkExpiresAt)}. In an emergency call 112.</p>
      </div>
    </div>
  )
}
