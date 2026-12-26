import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Ban, Check, ChevronLeft, Copy, Flag, Luggage, MessageCircle, Pencil, Phone, Play, Share2, ShieldAlert, Star, Users, Venus, X } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { formatDateTime, relativeTime, rupees, vehicleLabel } from '@/lib/format'
import type { Place, RideDetail, ReviewTarget, ShareLink } from '@/lib/types'
import { PlacePicker } from '@/components/PlacePicker'
import { RouteLine, StatusBadge } from '@/components/RideCard'
import { RouteMap } from '@/components/RouteMap'
import { ReportModal } from '@/components/ReportModal'
import { Avatar, Badge, Button, ErrorState, Modal, Notice, Spinner, Stars, TextArea, Toggle, VerifiedBadge, cn } from '@/components/ui'
import { useToast } from '@/components/Toast'

export default function RideDetails() {
  const { id } = useParams()
  const { user } = useAuth()
  const q = useQuery({ queryKey: ['ride', id], queryFn: () => api<RideDetail>(`/rides/${id}`) })

  if (q.isLoading) return <Spinner label="Loading ride" />
  if (q.isError)
    return (
      <div className="mx-auto max-w-lg">
        <ErrorState message={(q.error as { status?: number }).status === 404 ? 'This ride doesn’t exist or isn’t available to you.' : errorMessage(q.error)} />
        <div className="mt-4 text-center"><Link to="/discover" className="font-semibold underline">Find another ride</Link></div>
      </div>
    )
  const d = q.data!
  const r = d.ride
  const isHost = d.viewerRole === 'HOST'
  const active = ['OPEN', 'FULL', 'IN_PROGRESS'].includes(r.status)

  return (
    <div className="mx-auto max-w-5xl">
      <Link to="/my-rides" className="mb-3 inline-flex items-center gap-1 text-[14px] text-ink-500 hover:text-ink-900"><ChevronLeft className="size-4" /> My rides</Link>
      <div className="grid gap-6 lg:grid-cols-[1fr_360px]">
        <div className="space-y-5">
          <section className="card p-5">
            <div className="mb-4 flex flex-wrap items-center gap-2">
              <StatusBadge status={r.status} />
              {r.womenOnly && <Badge tone="dark"><Venus className="size-3" /> Women only</Badge>}
              <Badge>{vehicleLabel[r.vehicleType]}</Badge>
              {r.routeSource === 'ESTIMATE' && <Badge tone="warn">Route estimated</Badge>}
            </div>
            <p className="font-display text-2xl font-semibold">{formatDateTime(r.departureTime)}</p>
            {r.flexibilityMinutes > 0 && <p className="text-[14px] text-ink-500">Flexible by ±{r.flexibilityMinutes} minutes</p>}
            <div className="mt-5"><RouteLine from={r.origin.name} to={r.destination.name} /></div>
            <dl className="mt-5 grid grid-cols-3 gap-2 rounded-xl bg-paper-2 p-3 text-center">
              <div><dt className="text-[11px] text-ink-500">Distance</dt><dd className="font-semibold">{r.routeDistanceKm} km</dd></div>
              <div><dt className="text-[11px] text-ink-500">Seats left</dt><dd className="font-semibold">{r.seatsAvailable} of {r.totalSeats}</dd></div>
              <div><dt className="text-[11px] text-ink-500">Trip fare</dt><dd className="font-semibold">{rupees(r.estimatedFare)}</dd></div>
            </dl>
            {r.status === 'CANCELLED' && (
              <div className="mt-4">
                {d.cancelReason?.startsWith('Expired') ? (
                  <Notice tone="info">This ride closed automatically: its departure time passed and nobody joined.</Notice>
                ) : (
                  <Notice tone="danger">This ride was cancelled{d.cancelReason ? `: ${d.cancelReason}` : '.'}</Notice>
                )}
              </div>
            )}
          </section>

          <RouteMap
            className="h-72"
            lines={[{ points: d.route, kind: 'host' }]}
            points={[
              { at: r.origin.location, label: r.origin.name, kind: 'start' },
              { at: r.destination.location, label: r.destination.name, kind: 'end' },
            ]}
          />

          {(d.notes || d.pickupNotes || d.luggageAllowed || d.noSmoking) && (
            <section className="card space-y-3 p-5 text-[15px]">
              <h2 className="text-lg font-semibold">Trip details</h2>
              {d.pickupNotes && <p><span className="text-ink-500">Pickup: </span>{d.pickupNotes}</p>}
              {d.notes && <p className="whitespace-pre-line">{d.notes}</p>}
              <div className="flex flex-wrap gap-2">
                {d.luggageAllowed && <Badge><Luggage className="size-3.5" /> Luggage welcome</Badge>}
                {d.noSmoking && <Badge><Ban className="size-3.5" /> No smoking</Badge>}
              </div>
            </section>
          )}

          {d.participants && <Participants detail={d} />}
          {d.fare && <FareBreakdown detail={d} meId={user!.id} />}
          {d.canReview && <Reviews rideId={r.id} />}
        </div>

        <aside className="space-y-4 lg:sticky lg:top-24 lg:self-start">
          <HostCard detail={d} />
          {isHost && active && <HostActions detail={d} />}
          {d.viewerRole === 'NONE' && <RequestPanel detail={d} />}
          {d.viewerRole === 'REQUESTED' && d.myRequest && <MyRequestPanel detail={d} />}
          {d.viewerRole === 'PARTICIPANT' && active && <ParticipantActions detail={d} />}
          {d.canChat && (
            <Link to={`/rides/${r.id}/chat`} className="block"><Button block variant="signal" icon={<MessageCircle className="size-4" />}>Open group chat</Button></Link>
          )}
          {(isHost || d.viewerRole === 'PARTICIPANT') && active && <SharePanel rideId={r.id} />}
        </aside>
      </div>
    </div>
  )
}

function HostCard({ detail: d }: { detail: RideDetail }) {
  const { user } = useAuth()
  const [reporting, setReporting] = useState(false)
  const h = d.ride.host
  const self = h.id === user?.id
  return (
    <div className="card p-4">
      <p className="mb-3 text-[12px] font-semibold uppercase tracking-wide text-ink-400">Host</p>
      <Link to={self ? '/profile' : `/users/${h.id}`} className="flex items-center gap-3 hover:opacity-90">
        <Avatar name={h.fullName} url={h.avatarUrl} size={48} />
        <div className="min-w-0">
          <p className="flex items-center gap-1.5 truncate font-semibold">{h.fullName}{self && <span className="font-normal text-ink-500">(you)</span>}</p>
          <div className="mt-0.5 flex flex-wrap items-center gap-2">
            <VerifiedBadge level={h.verificationLevel} />
            <Stars value={h.rating} />
          </div>
        </div>
      </Link>
      <p className="mt-3 text-[13px] text-ink-500">
        {h.ridesCompleted === 0 ? 'No completed rides yet' : `${h.ridesCompleted} completed ${h.ridesCompleted === 1 ? 'ride' : 'rides'} · ${Math.round(h.reliability * 100)}% reliability`}{h.department ? ` · ${h.department}` : ''}
      </p>
      {!self && (
        <button onClick={() => setReporting(true)} className="mt-3 inline-flex items-center gap-1.5 text-[13px] font-medium text-ink-500 hover:text-danger">
          <Flag className="size-3.5" /> Report or block
        </button>
      )}
      {reporting && <ReportModal userId={h.id} userName={h.fullName} rideId={d.ride.id} onClose={() => setReporting(false)} />}
    </div>
  )
}

function useRideAction(rideId: string) {
  const qc = useQueryClient()
  const toast = useToast()
  return (path: string, success: string, body?: unknown) =>
    api(path, { method: 'POST', body })
      .then(() => {
        qc.invalidateQueries({ queryKey: ['ride', rideId] })
        qc.invalidateQueries({ queryKey: ['my-rides'] })
        toast(success)
      })
      .catch((err) => toast(errorMessage(err), 'error'))
}

function HostActions({ detail: d }: { detail: RideDetail }) {
  const r = d.ride
  const run = useRideAction(r.id)
  const [busy, setBusy] = useState<string | null>(null)
  const [cancelOpen, setCancelOpen] = useState(false)
  const [reason, setReason] = useState('')
  const startsIn = new Date(r.departureTime).getTime() - Date.now()
  const canStart = r.status !== 'IN_PROGRESS' && startsIn <= 90 * 60_000
  const act = async (key: string, path: string, msg: string, body?: unknown) => {
    setBusy(key)
    await run(path, msg, body)
    setBusy(null)
  }
  return (
    <div className="card space-y-2 p-4">
      <p className="text-[12px] font-semibold uppercase tracking-wide text-ink-400">Manage ride</p>
      <Link to={`/rides/${r.id}/requests`} className="block">
        <Button block variant="primary" icon={<Users className="size-4" />}>
          Join requests{d.pendingRequestCount ? <span className="ml-1 rounded-full bg-signal-400 px-2 text-[12px] text-ink-950">{d.pendingRequestCount}</span> : null}
        </Button>
      </Link>
      {r.status !== 'IN_PROGRESS' && (
        <Link to={`/rides/${r.id}/edit`} className="block"><Button block variant="secondary" icon={<Pencil className="size-4" />}>Edit ride</Button></Link>
      )}
      {r.status === 'IN_PROGRESS' ? (
        <Button block variant="signal" icon={<Check className="size-4" />} loading={busy === 'complete'} onClick={() => act('complete', `/rides/${r.id}/complete`, 'Ride completed. Don’t forget to rate your co-riders.')}>Mark as completed</Button>
      ) : (
        <Button block variant="secondary" icon={<Play className="size-4" />} disabled={!canStart} loading={busy === 'start'} onClick={() => act('start', `/rides/${r.id}/start`, 'Ride started. Have a safe trip!')} title={canStart ? undefined : 'Available 90 minutes before departure'}>
          {canStart ? 'Start ride' : 'Start ride (from 90 min before)'}
        </Button>
      )}
      {r.status !== 'IN_PROGRESS' && (
        <Button block variant="ghost" className="text-danger" icon={<X className="size-4" />} onClick={() => setCancelOpen(true)}>Cancel ride</Button>
      )}
      <Modal
        open={cancelOpen}
        onClose={() => setCancelOpen(false)}
        title="Cancel this ride?"
        footer={
          <>
            <Button variant="ghost" onClick={() => setCancelOpen(false)}>Keep ride</Button>
            <Button variant="danger" loading={busy === 'cancel'} onClick={async () => { await act('cancel', `/rides/${r.id}/cancel`, 'Ride cancelled. Riders have been notified.', { reason: reason.trim() || undefined }); setCancelOpen(false) }}>Cancel ride</Button>
          </>
        }
      >
        <p className="mb-3 text-[14px] text-ink-600">Everyone who requested or joined will be notified. Frequent cancellations lower your reliability score.</p>
        <TextArea label="Reason (shared with riders)" maxLength={300} value={reason} onChange={(e) => setReason(e.target.value)} />
      </Modal>
    </div>
  )
}

function RequestPanel({ detail: d }: { detail: RideDetail }) {
  const r = d.ride
  const toast = useToast()
  const qc = useQueryClient()
  const [pickup, setPickup] = useState<Place | null>(r.origin)
  const [dropoff, setDropoff] = useState<Place | null>(r.destination)
  const [message, setMessage] = useState('')
  const mut = useMutation({
    mutationFn: () => api(`/rides/${r.id}/requests`, { body: { pickup, dropoff, message: message.trim() || undefined } }),
    onSuccess: () => {
      toast('Request sent to the host.')
      qc.invalidateQueries({ queryKey: ['ride', r.id] })
      qc.invalidateQueries({ queryKey: ['my-rides'] })
    },
  })
  if (!d.canRequest) return <Notice tone="warn">{d.requestBlockedReason ?? 'You can’t request this ride.'}</Notice>
  return (
    <div className="card space-y-3 p-4">
      <p className="font-semibold">Request to join</p>
      <p className="text-[13px] text-ink-500">Join and leave anywhere along the route. Your share depends on how far you ride.</p>
      <PlacePicker label="I’ll join at" value={pickup} onChange={setPickup} />
      <PlacePicker label="I’ll get off at" value={dropoff} onChange={setDropoff} />
      <TextArea label="Message (optional)" maxLength={300} value={message} onChange={(e) => setMessage(e.target.value)} />
      {mut.isError && <Notice tone="danger">{errorMessage(mut.error)}</Notice>}
      <Button block loading={mut.isPending} disabled={!pickup || !dropoff} onClick={() => mut.mutate()}>Send request</Button>
    </div>
  )
}

function MyRequestPanel({ detail: d }: { detail: RideDetail }) {
  const req = d.myRequest!
  const run = useRideAction(d.ride.id)
  const [busy, setBusy] = useState(false)
  const tone = req.status === 'PENDING' ? 'warn' : req.status === 'REJECTED' ? 'danger' : 'neutral'
  return (
    <div className="card space-y-3 p-4">
      <div className="flex items-center justify-between">
        <p className="font-semibold">Your request</p>
        <Badge tone={tone}>{req.status.toLowerCase()}</Badge>
      </div>
      <p className="text-[14px] text-ink-600">{req.pickupName} → {req.dropoffName}</p>
      <p className="text-[12px] text-ink-400">Sent {relativeTime(req.createdAt)}</p>
      {req.status === 'PENDING' && (
        <Button block variant="secondary" loading={busy} onClick={async () => { setBusy(true); await run(`/requests/${req.id}/withdraw`, 'Request withdrawn.'); setBusy(false) }}>Withdraw request</Button>
      )}
    </div>
  )
}

function ParticipantActions({ detail: d }: { detail: RideDetail }) {
  const run = useRideAction(d.ride.id)
  const [open, setOpen] = useState(false)
  const [busy, setBusy] = useState(false)
  if (d.ride.status === 'IN_PROGRESS') return null
  return (
    <>
      <Button block variant="ghost" className="text-danger" onClick={() => setOpen(true)}>Leave this ride</Button>
      <Modal
        open={open}
        onClose={() => setOpen(false)}
        title="Leave this ride?"
        footer={
          <>
            <Button variant="ghost" onClick={() => setOpen(false)}>Stay</Button>
            <Button variant="danger" loading={busy} onClick={async () => { setBusy(true); await run(`/rides/${d.ride.id}/leave`, 'You left the ride. The host has been notified.'); setBusy(false); setOpen(false) }}>Leave ride</Button>
          </>
        }
      >
        <p className="text-[14px] text-ink-600">Your seat goes back to the host and the fare is re-split among everyone else. Leaving often lowers your reliability score.</p>
      </Modal>
    </>
  )
}

function Participants({ detail: d }: { detail: RideDetail }) {
  const { user } = useAuth()
  const [reporting, setReporting] = useState<{ id: string; name: string } | null>(null)
  return (
    <section className="card p-5">
      <h2 className="mb-3 text-lg font-semibold">Riders ({d.participants!.length})</h2>
      {d.participants!.length === 0 ? (
        <p className="text-[14px] text-ink-500">No confirmed riders yet.</p>
      ) : (
        <ul className="divide-y divide-line">
          {d.participants!.map((p) => (
            <li key={p.userId} className="flex items-center gap-3 py-3">
              <Avatar name={p.fullName} url={p.avatarUrl} size={40} />
              <div className="min-w-0 flex-1">
                <Link to={p.userId === user?.id ? '/profile' : `/users/${p.userId}`} className="flex items-center gap-1.5 font-medium hover:underline">
                  {p.fullName}{p.userId === user?.id && <span className="font-normal text-ink-500">(you)</span>}
                  <VerifiedBadge level={p.verificationLevel} compact />
                </Link>
                <p className="truncate text-[13px] text-ink-500">{p.pickupName} → {p.dropoffName}</p>
              </div>
              {p.phone && (
                <a href={`tel:${p.phone.replace(/\s/g, '')}`} className="rounded-lg p-2 text-ink-600 hover:bg-paper-2" aria-label={`Call ${p.fullName}`}><Phone className="size-4" /></a>
              )}
              {p.userId !== user?.id && (
                <button onClick={() => setReporting({ id: p.userId, name: p.fullName })} className="rounded-lg p-2 text-ink-400 hover:bg-paper-2 hover:text-danger" aria-label={`Report ${p.fullName}`}><ShieldAlert className="size-4" /></button>
              )}
            </li>
          ))}
        </ul>
      )}
      {reporting && <ReportModal userId={reporting.id} userName={reporting.name} rideId={d.ride.id} onClose={() => setReporting(null)} />}
    </section>
  )
}

function FareBreakdown({ detail: d, meId }: { detail: RideDetail; meId: string }) {
  const f = d.fare!
  const total = f.lines.reduce((s, l) => s + l.amount, 0)
  return (
    <section className="card p-5">
      <div className="mb-1 flex items-center justify-between">
        <h2 className="text-lg font-semibold">Fare split</h2>
        {f.estimate && <Badge tone="warn">Estimate</Badge>}
      </div>
      <p className="mb-4 text-[13px] text-ink-500">{f.method}</p>
      <table className="w-full text-[14px]">
        <thead className="sr-only"><tr><th>Person</th><th>Segment</th><th>Share</th></tr></thead>
        <tbody className="divide-y divide-line">
          {f.lines.map((l) => (
            <tr key={l.userId} className={cn(l.userId === meId && 'font-semibold')}>
              <td className="py-2.5 pr-2">
                {l.name}{l.userId === meId && ' (you)'}
                <span className="block text-[12px] font-normal text-ink-500">{l.role === 'HOST' ? 'Host · full route' : `${l.from} → ${l.to}`} · {l.distanceKm} km</span>
              </td>
              <td className="py-2.5 text-right tabular-nums">{rupees(l.amount)}</td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr className="border-t-2 border-ink-900 font-semibold"><td className="pt-2.5">Total</td><td className="pt-2.5 text-right tabular-nums">{rupees(total)}</td></tr>
        </tfoot>
      </table>
      <p className="mt-3 text-[12px] text-ink-500">Settle payments directly with the host. Ride Finder doesn’t handle money.</p>
    </section>
  )
}

function Reviews({ rideId }: { rideId: string }) {
  const qc = useQueryClient()
  const toast = useToast()
  const targets = useQuery({ queryKey: ['review-targets', rideId], queryFn: () => api<ReviewTarget[]>(`/rides/${rideId}/review-targets`) })
  const [open, setOpen] = useState<ReviewTarget | null>(null)
  const [rating, setRating] = useState(5)
  const [comment, setComment] = useState('')
  const mut = useMutation({
    mutationFn: () => api(`/rides/${rideId}/reviews`, { body: { revieweeId: open!.userId, rating, comment: comment.trim() || undefined } }),
    onSuccess: () => {
      toast('Thanks for your review.')
      setOpen(null)
      setComment('')
      setRating(5)
      qc.invalidateQueries({ queryKey: ['review-targets', rideId] })
    },
  })
  if (!targets.data?.length) return null
  return (
    <section className="card p-5">
      <h2 className="text-lg font-semibold">Rate your co-travellers</h2>
      <p className="mb-3 text-[13px] text-ink-500">Reviews are visible on profiles and help everyone ride safely.</p>
      <ul className="divide-y divide-line">
        {targets.data.map((t) => (
          <li key={t.userId} className="flex items-center gap-3 py-3">
            <Avatar name={t.fullName} url={t.avatarUrl} size={36} />
            <div className="flex-1">
              <p className="font-medium">{t.fullName}</p>
              <p className="text-[12px] text-ink-500">{t.role === 'HOST' ? 'Host' : 'Rider'}</p>
            </div>
            {t.reviewed ? <Badge tone="ok"><Check className="size-3" /> Reviewed</Badge> : <Button size="sm" variant="secondary" onClick={() => setOpen(t)}>Rate</Button>}
          </li>
        ))}
      </ul>
      <Modal
        open={!!open}
        onClose={() => setOpen(null)}
        title={`Rate ${open?.fullName ?? ''}`}
        footer={<><Button variant="ghost" onClick={() => setOpen(null)}>Cancel</Button><Button loading={mut.isPending} onClick={() => mut.mutate()}>Submit review</Button></>}
      >
        <div role="radiogroup" aria-label="Rating" className="mb-4 flex gap-1">
          {[1, 2, 3, 4, 5].map((n) => (
            <button key={n} role="radio" aria-checked={rating === n} aria-label={`${n} star${n > 1 ? 's' : ''}`} onClick={() => setRating(n)} className="rounded-lg p-1">
              <Star className={cn('size-8', n <= rating ? 'fill-ink-900 text-ink-900' : 'text-ink-300')} />
            </button>
          ))}
        </div>
        <TextArea label="Comment (optional)" maxLength={500} value={comment} onChange={(e) => setComment(e.target.value)} />
        {mut.isError && <div className="mt-3"><Notice tone="danger">{errorMessage(mut.error)}</Notice></div>}
      </Modal>
    </section>
  )
}

function SharePanel({ rideId }: { rideId: string }) {
  const qc = useQueryClient()
  const toast = useToast()
  const [open, setOpen] = useState(false)
  const [hours, setHours] = useState(6)
  const [withParticipants, setWithParticipants] = useState(false)
  const [withContacts, setWithContacts] = useState(false)
  const [created, setCreated] = useState<string | null>(null)
  const links = useQuery({ queryKey: ['shares', rideId], queryFn: () => api<ShareLink[]>(`/rides/${rideId}/shares`), enabled: open })
  const create = useMutation({
    mutationFn: () => api<{ url: string; token: string }>(`/rides/${rideId}/shares`, { body: { hours, includeParticipants: withParticipants, includeEmergencyContacts: withContacts } }),
    onSuccess: (res) => {
      setCreated(`${window.location.origin}/trip/${res.token}`)
      qc.invalidateQueries({ queryKey: ['shares', rideId] })
    },
  })
  const revoke = useMutation({
    mutationFn: (id: string) => api(`/shares/${id}/revoke`, { method: 'POST' }),
    onSuccess: () => {
      toast('Link revoked.')
      qc.invalidateQueries({ queryKey: ['shares', rideId] })
    },
  })
  return (
    <>
      <Button block variant="secondary" icon={<Share2 className="size-4" />} onClick={() => setOpen(true)}>Share trip details</Button>
      <Modal open={open} onClose={() => { setOpen(false); setCreated(null) }} title="Share trip with someone you trust">
        <p className="mb-3 text-[14px] text-ink-600">
          Creates a private, read-only link with the route, time and host’s first name. It is <strong>not live location tracking</strong>. Anyone with the link can view it until it expires or you revoke it.
        </p>
        {created ? (
          <div className="space-y-3">
            <div className="flex items-center gap-2 rounded-xl bg-paper-2 p-3">
              <code className="min-w-0 flex-1 truncate text-[13px]">{created}</code>
              <Button size="sm" variant="secondary" icon={<Copy className="size-3.5" />} onClick={() => navigator.clipboard.writeText(created).then(() => toast('Link copied.'))}>Copy</Button>
            </div>
            <p className="text-[12px] text-ink-500">This link is shown once. Create a new one if you lose it.</p>
          </div>
        ) : (
          <div className="space-y-1">
            <label className="label block" htmlFor="share-hours">Link expires after</label>
            <select id="share-hours" className="input" value={hours} onChange={(e) => setHours(Number(e.target.value))}>
              {[2, 6, 12, 24, 48].map((h) => <option key={h} value={h}>{h} hours</option>)}
            </select>
            <Toggle label="Include co-riders’ first names" checked={withParticipants} onChange={setWithParticipants} />
            <Toggle label="Include my emergency contacts" description="Lets the viewer see who to call." checked={withContacts} onChange={setWithContacts} />
            {create.isError && <Notice tone="danger">{errorMessage(create.error)}</Notice>}
            <div className="pt-2"><Button block loading={create.isPending} onClick={() => create.mutate()}>Create link</Button></div>
          </div>
        )}
        {links.data && links.data.length > 0 && (
          <div className="mt-5 border-t border-line pt-4">
            <p className="mb-2 text-[13px] font-semibold text-ink-600">Your links</p>
            <ul className="space-y-2">
              {links.data.map((l) => (
                <li key={l.id} className="flex items-center justify-between gap-2 text-[13px]">
                  <span>
                    {l.active ? `Active until ${formatDateTime(l.expiresAt)}` : l.revokedAt ? 'Revoked' : 'Expired'}
                    <span className="text-ink-500"> · {l.viewCount} views</span>
                  </span>
                  {l.active && <Button size="sm" variant="ghost" className="text-danger" loading={revoke.isPending && revoke.variables === l.id} onClick={() => revoke.mutate(l.id)}>Revoke</Button>}
                </li>
              ))}
            </ul>
          </div>
        )}
      </Modal>
    </>
  )
}
