import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Check, ChevronLeft, Inbox, X } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { formatDateTime, relativeTime, rupees } from '@/lib/format'
import type { JoinRequest, RideDetail } from '@/lib/types'
import { Avatar, Badge, Button, EmptyState, ErrorState, Modal, PageHeader, Spinner, Stars, TextArea, VerifiedBadge } from '@/components/ui'
import { useToast } from '@/components/Toast'

export default function JoinRequests() {
  const { id } = useParams()
  const qc = useQueryClient()
  const toast = useToast()
  const ride = useQuery({ queryKey: ['ride', id], queryFn: () => api<RideDetail>(`/rides/${id}`) })
  const reqs = useQuery({ queryKey: ['requests', id], queryFn: () => api<JoinRequest[]>(`/rides/${id}/requests`), refetchInterval: 30_000 })
  const [rejecting, setRejecting] = useState<JoinRequest | null>(null)
  const [note, setNote] = useState('')

  const decide = useMutation({
    mutationFn: ({ req, action, note }: { req: JoinRequest; action: 'accept' | 'reject'; note?: string }) =>
      api(`/requests/${req.id}/${action}`, { method: 'POST', body: note ? { note } : undefined }),
    onSuccess: (_d, v) => {
      toast(v.action === 'accept' ? `${v.req.rider.fullName.split(' ')[0]} is in. They can now see the group chat.` : 'Request declined.')
      qc.invalidateQueries({ queryKey: ['requests', id] })
      qc.invalidateQueries({ queryKey: ['ride', id] })
      qc.invalidateQueries({ queryKey: ['my-rides'] })
      setRejecting(null)
      setNote('')
    },
    onError: (err) => {
      toast(errorMessage(err), 'error')
      qc.invalidateQueries({ queryKey: ['requests', id] })
      qc.invalidateQueries({ queryKey: ['ride', id] })
    },
  })

  if (ride.isLoading || reqs.isLoading) return <Spinner />
  if (ride.isError || reqs.isError) return <ErrorState message={errorMessage(ride.error ?? reqs.error)} />
  const r = ride.data!.ride
  const pending = reqs.data!.filter((x) => x.status === 'PENDING')
  const decided = reqs.data!.filter((x) => x.status !== 'PENDING')
  const full = r.seatsAvailable === 0

  return (
    <div className="mx-auto max-w-3xl">
      <Link to={`/rides/${id}`} className="mb-3 inline-flex items-center gap-1 text-[14px] text-ink-500 hover:text-ink-900"><ChevronLeft className="size-4" /> Back to ride</Link>
      <PageHeader title="Join requests" subtitle={`${r.origin.name} → ${r.destination.name} · ${formatDateTime(r.departureTime)}`} />
      <div className="mb-4 flex items-center gap-2 text-[14px]">
        <Badge tone={full ? 'warn' : 'ok'}>{r.seatsAvailable} of {r.totalSeats} seats left</Badge>
        {full && <span className="text-ink-500">Ride is full. Pending requests can’t be accepted unless someone leaves.</span>}
      </div>
      {pending.length === 0 ? (
        <div className="card"><EmptyState icon={<Inbox className="size-6" />} title="No pending requests" body="We’ll notify you when someone asks to join." /></div>
      ) : (
        <ul className="space-y-3">
          {pending.map((q) => (
            <li key={q.id} className="card p-4">
              <div className="flex items-start gap-3">
                <Avatar name={q.rider.fullName} url={q.rider.avatarUrl} size={44} />
                <div className="min-w-0 flex-1">
                  <Link to={`/users/${q.rider.id}`} className="flex items-center gap-1.5 font-semibold hover:underline">{q.rider.fullName}<VerifiedBadge level={q.rider.verificationLevel} compact /></Link>
                  <p className="flex flex-wrap items-center gap-x-2 text-[13px] text-ink-500">
                    <Stars value={q.rider.rating} /> · {q.rider.ridesCompleted === 0 ? 'no rides yet' : `${q.rider.ridesCompleted} rides · ${Math.round(q.rider.reliability * 100)}% reliable`}{q.rider.department ? ` · ${q.rider.department}` : ''}
                  </p>
                </div>
                <span className="shrink-0 text-[12px] text-ink-400">{relativeTime(q.createdAt)}</span>
              </div>
              <div className="mt-3 rounded-xl bg-paper-2 p-3 text-[14px]">
                <p><span className="text-ink-500">Joins at </span>{q.pickupName}</p>
                <p><span className="text-ink-500">Leaves at </span>{q.dropoffName}</p>
                <p className="mt-1 text-[13px] text-ink-500">{q.distanceKm} km with you · estimated share {rupees(q.estimatedContribution)}</p>
              </div>
              {q.message && <p className="mt-3 rounded-xl border border-line p-3 text-[14px] italic text-ink-700">“{q.message}”</p>}
              <div className="mt-3 flex justify-end gap-2">
                <Button variant="secondary" size="sm" icon={<X className="size-4" />} onClick={() => setRejecting(q)}>Decline</Button>
                <Button size="sm" icon={<Check className="size-4" />} disabled={full} loading={decide.isPending && decide.variables?.req.id === q.id && decide.variables.action === 'accept'} onClick={() => decide.mutate({ req: q, action: 'accept' })}>Accept</Button>
              </div>
            </li>
          ))}
        </ul>
      )}
      {decided.length > 0 && (
        <section className="mt-8">
          <h2 className="mb-3 text-lg font-semibold">Earlier requests</h2>
          <ul className="card divide-y divide-line">
            {decided.map((q) => (
              <li key={q.id} className="flex items-center gap-3 p-3 text-[14px]">
                <Avatar name={q.rider.fullName} url={q.rider.avatarUrl} size={32} />
                <span className="min-w-0 flex-1 truncate">{q.rider.fullName} · {q.pickupName} → {q.dropoffName}</span>
                <Badge tone={q.status === 'ACCEPTED' ? 'ok' : 'neutral'}>{q.status.toLowerCase()}</Badge>
              </li>
            ))}
          </ul>
        </section>
      )}
      <Modal
        open={!!rejecting}
        onClose={() => setRejecting(null)}
        title={`Decline ${rejecting?.rider.fullName.split(' ')[0] ?? ''}’s request?`}
        footer={<><Button variant="ghost" onClick={() => setRejecting(null)}>Cancel</Button><Button variant="danger" loading={decide.isPending} onClick={() => decide.mutate({ req: rejecting!, action: 'reject', note: note.trim() || undefined })}>Decline</Button></>}
      >
        <TextArea label="Note to rider (optional)" maxLength={300} placeholder="Sorry, my cab is full of luggage." value={note} onChange={(e) => setNote(e.target.value)} />
      </Modal>
    </div>
  )
}
