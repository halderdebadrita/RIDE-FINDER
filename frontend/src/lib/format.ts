import type { RideStatus, VehicleType } from './types'

const TZ = 'Asia/Kolkata'

export function formatDateTime(iso: string) {
  return new Intl.DateTimeFormat('en-IN', {
    weekday: 'short', day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit', timeZone: TZ,
  }).format(new Date(iso))
}

export function formatTime(iso: string) {
  return new Intl.DateTimeFormat('en-IN', { hour: 'numeric', minute: '2-digit', timeZone: TZ }).format(new Date(iso))
}

export function formatDay(iso: string) {
  const d = new Date(iso)
  const today = new Date()
  const key = (x: Date) => new Intl.DateTimeFormat('en-CA', { timeZone: TZ }).format(x)
  const tomorrow = new Date(today.getTime() + 86_400_000)
  if (key(d) === key(today)) return 'Today'
  if (key(d) === key(tomorrow)) return 'Tomorrow'
  return new Intl.DateTimeFormat('en-IN', { weekday: 'short', day: 'numeric', month: 'short', timeZone: TZ }).format(d)
}

export function relativeTime(iso: string) {
  const diff = (Date.now() - new Date(iso).getTime()) / 1000
  if (diff < 60) return 'just now'
  if (diff < 3600) return `${Math.floor(diff / 60)}m ago`
  if (diff < 86400) return `${Math.floor(diff / 3600)}h ago`
  if (diff < 604800) return `${Math.floor(diff / 86400)}d ago`
  return formatDay(iso)
}

export function rupees(n: number) {
  return '₹' + n.toLocaleString('en-IN')
}

export const vehicleLabel: Record<VehicleType, string> = {
  CAB: 'Cab',
  AUTO: 'Auto',
  PERSONAL_CAR: 'Personal car',
  OTHER: 'Other',
}

export const statusLabel: Record<RideStatus, string> = {
  OPEN: 'Open',
  FULL: 'Full',
  IN_PROGRESS: 'In progress',
  COMPLETED: 'Completed',
  CANCELLED: 'Cancelled',
}

/** Current date (yyyy-mm-dd) and time (HH:mm) in IST, for date/time inputs. */
export function istNowParts(offsetMinutes = 0) {
  const d = new Date(Date.now() + offsetMinutes * 60_000)
  const date = new Intl.DateTimeFormat('en-CA', { timeZone: TZ }).format(d)
  const time = new Intl.DateTimeFormat('en-GB', { timeZone: TZ, hour: '2-digit', minute: '2-digit', hour12: false }).format(d)
  return { date, time }
}

/** Interprets a date + time typed by the user as IST and returns an ISO instant. */
export function istToIso(date: string, time: string) {
  return new Date(`${date}T${time}:00+05:30`).toISOString()
}

export function initials(name: string) {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]!.toUpperCase())
    .join('')
}

export function firstName(name: string) {
  return name.split(/\s+/)[0] ?? name
}
