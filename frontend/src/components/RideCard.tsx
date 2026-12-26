import { Link } from 'react-router-dom'
import { Clock, Users, Venus } from 'lucide-react'
import { formatDay, formatTime, rupees, statusLabel, vehicleLabel } from '@/lib/format'
import type { RideSummary } from '@/lib/types'
import { Avatar, Badge, Stars, VerifiedBadge, cn } from './ui'

export function RouteLine({ from, to, compact }: { from: string; to: string; compact?: boolean }) {
  return (
    <div className="flex gap-3">
      <div className="flex flex-col items-center pt-1.5" aria-hidden>
        <span className="size-2.5 rounded-full border-2 border-ink-900 bg-paper" />
        <span className="my-1 w-0.5 flex-1 bg-ink-300" />
        <span className="size-2.5 rounded-full bg-ink-900" />
      </div>
      <div className={cn('min-w-0 flex-1', compact ? 'space-y-1.5' : 'space-y-3')}>
        <p className="truncate text-[15px] font-medium"><span className="sr-only">From </span>{from}</p>
        <p className="truncate text-[15px] font-medium"><span className="sr-only">To </span>{to}</p>
      </div>
    </div>
  )
}

export function StatusBadge({ status }: { status: RideSummary['status'] }) {
  const tone = status === 'OPEN' ? 'ok' : status === 'CANCELLED' ? 'danger' : status === 'IN_PROGRESS' ? 'signal' : status === 'FULL' ? 'warn' : 'neutral'
  return <Badge tone={tone}>{statusLabel[status]}</Badge>
}

export function RideCard({ ride, extra, to }: { ride: RideSummary; extra?: React.ReactNode; to?: string }) {
  return (
    <Link to={to ?? `/rides/${ride.id}`} className="card block p-4 transition hover:-translate-y-0.5 hover:shadow-[var(--shadow-pop)] focus-visible:-translate-y-0.5">
      <div className="mb-3 flex items-center justify-between gap-2">
        <div className="flex items-center gap-2 text-[14px] font-semibold">
          <Clock className="size-4 text-ink-500" aria-hidden />
          {formatDay(ride.departureTime)}, {formatTime(ride.departureTime)}
          {ride.flexibilityMinutes > 0 && <span className="font-normal text-ink-500">±{ride.flexibilityMinutes}m</span>}
        </div>
        <div className="flex items-center gap-1.5">
          {ride.womenOnly && (
            <Badge tone="dark"><Venus className="size-3" aria-hidden /> Women only</Badge>
          )}
          {ride.status !== 'OPEN' && <StatusBadge status={ride.status} />}
        </div>
      </div>
      <RouteLine from={ride.origin.name} to={ride.destination.name} />
      <div className="mt-4 flex items-center justify-between gap-3 border-t border-line pt-3">
        <div className="flex min-w-0 items-center gap-2.5">
          <Avatar name={ride.host.fullName} url={ride.host.avatarUrl} size={32} />
          <div className="min-w-0">
            <p className="flex items-center gap-1.5 truncate text-[14px] font-medium">
              {ride.host.fullName}
              <VerifiedBadge level={ride.host.verificationLevel} compact />
            </p>
            <Stars value={ride.host.rating} />
          </div>
        </div>
        <div className="shrink-0 text-right">
          <p className="text-[15px] font-semibold">{rupees(ride.estimatedFare)}</p>
          <p className="flex items-center justify-end gap-1 text-[12px] text-ink-500">
            <Users className="size-3.5" aria-hidden />
            {ride.seatsAvailable}/{ride.totalSeats} seats · {vehicleLabel[ride.vehicleType]}
          </p>
        </div>
      </div>
      {extra}
    </Link>
  )
}
