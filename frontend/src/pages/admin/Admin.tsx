import { useState } from 'react'
import { Link, NavLink, Navigate, Route, Routes } from 'react-router-dom'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Search } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { formatDateTime, relativeTime, rupees } from '@/lib/format'
import type { Page, ReportItem, Review, RideSummary, RideStatus } from '@/lib/types'
import { reportCategories } from '@/components/ReportModal'
import { StatusBadge } from '@/components/RideCard'
import { Badge, Button, EmptyState, ErrorState, Modal, Notice, PageHeader, SelectInput, Skeleton, Stars, TextArea, TextInput, cn } from '@/components/ui'
import { useToast } from '@/components/Toast'

interface Dashboard {
  registeredStudents: number
  verifiedStudents: number
  activeRides: number
  completedRides: number
  cancelledRides: number
  pendingJoinRequests: number
  averageParticipantsPerRide: number
  estimatedSavingsRupees: number
  cancellationRate: number
  openReports: number
  suspendedUsers: number
  popularRoutes: { origin: string; destination: string; rides: number }[]
}

interface AdminUser {
  id: string
  email: string
  fullName: string
  department?: string
  yearOfStudy?: number
  role: 'STUDENT' | 'ADMIN'
  status: 'ACTIVE' | 'SUSPENDED' | 'BANNED'
  emailVerified: boolean
  verificationLevel: string
  suspendedUntil?: string
  rating?: number
  ridesCompleted: number
  ridesCancelled: number
  createdAt: string
}

interface Audit {
  id: string
  adminName: string
  action: string
  targetType: string
  targetId: string
  details?: string
  createdAt: string
}

const tabs = [
  { to: '', label: 'Overview' },
  { to: 'users', label: 'Users' },
  { to: 'reports', label: 'Reports' },
  { to: 'rides', label: 'Rides' },
  { to: 'reviews', label: 'Reviews' },
  { to: 'audit', label: 'Audit log' },
]

export default function Admin() {
  return (
    <div>
      <PageHeader title="Admin" subtitle="Moderation and platform health. Every action is recorded in the audit log." />
      <nav className="mb-6 flex gap-1 overflow-x-auto border-b border-line" aria-label="Admin sections">
        {tabs.map((t) => (
          <NavLink key={t.to} to={`/admin/${t.to}`} end={t.to === ''} className={({ isActive }) => cn('-mb-px whitespace-nowrap border-b-2 px-3 py-2.5 text-[15px] font-semibold', isActive ? 'border-ink-900 text-ink-900' : 'border-transparent text-ink-500 hover:text-ink-800')}>
            {t.label}
          </NavLink>
        ))}
      </nav>
      <Routes>
        <Route index element={<Overview />} />
        <Route path="users" element={<Users />} />
        <Route path="reports" element={<Reports />} />
        <Route path="rides" element={<Rides />} />
        <Route path="reviews" element={<Reviews />} />
        <Route path="audit" element={<AuditLog />} />
        <Route path="*" element={<Navigate to="/admin" replace />} />
      </Routes>
    </div>
  )
}

function Pager({ page, totalPages, onChange }: { page: number; totalPages: number; onChange: (p: number) => void }) {
  if (totalPages <= 1) return null
  return (
    <div className="mt-4 flex items-center justify-center gap-3">
      <Button size="sm" variant="secondary" disabled={page === 0} onClick={() => onChange(page - 1)}>Previous</Button>
      <span className="text-[14px] text-ink-500">Page {page + 1} of {totalPages}</span>
      <Button size="sm" variant="secondary" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>Next</Button>
    </div>
  )
}

function Stat({ label, value, tone }: { label: string; value: React.ReactNode; tone?: 'dark' }) {
  return (
    <div className={cn('rounded-2xl p-4', tone === 'dark' ? 'dark-surface bg-ink-900 text-paper' : 'card')}>
      <p className={cn('text-[13px]', tone === 'dark' ? 'text-ink-300' : 'text-ink-500')}>{label}</p>
      <p className={cn('mt-1 font-display text-3xl font-semibold', tone === 'dark' && 'text-signal-400')}>{value}</p>
    </div>
  )
}

function Overview() {
  const q = useQuery({ queryKey: ['admin', 'dashboard'], queryFn: () => api<Dashboard>('/admin/dashboard') })
  if (q.isLoading) return <div className="grid gap-3 sm:grid-cols-4"><Skeleton className="h-24" /><Skeleton className="h-24" /><Skeleton className="h-24" /><Skeleton className="h-24" /></div>
  if (q.isError) return <ErrorState message={errorMessage(q.error)} onRetry={() => q.refetch()} />
  const d = q.data!
  const maxRoute = Math.max(1, ...d.popularRoutes.map((r) => r.rides))
  return (
    <div className="space-y-6">
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <Stat label="Registered students" value={d.registeredStudents} />
        <Stat label="Verified students" value={d.verifiedStudents} />
        <Stat label="Active rides" value={d.activeRides} />
        <Stat label="Completed rides" value={d.completedRides} />
        <Stat label="Pending join requests" value={d.pendingJoinRequests} />
        <Stat label="Avg riders per completed ride" value={d.averageParticipantsPerRide.toFixed(1)} />
        <Stat label="Cancellation rate" value={`${Math.round(d.cancellationRate * 100)}%`} />
        <Stat label="Estimated student savings" value={rupees(d.estimatedSavingsRupees)} tone="dark" />
      </div>
      <div className="grid gap-4 lg:grid-cols-[1.4fr_1fr]">
        <section className="card p-5">
          <h2 className="mb-3 text-lg font-semibold">Popular routes</h2>
          {d.popularRoutes.length === 0 ? (
            <p className="text-[14px] text-ink-500">No rides yet.</p>
          ) : (
            <ul className="space-y-3">
              {d.popularRoutes.map((r) => (
                <li key={r.origin + r.destination}>
                  <div className="flex justify-between gap-3 text-[14px]"><span className="truncate">{r.origin} → {r.destination}</span><span className="font-semibold tabular-nums">{r.rides}</span></div>
                  <div className="mt-1 h-2 rounded-full bg-paper-2"><div className="h-2 rounded-full bg-ink-900" style={{ width: `${(r.rides / maxRoute) * 100}%` }} /></div>
                </li>
              ))}
            </ul>
          )}
        </section>
        <section className="card space-y-3 p-5">
          <h2 className="text-lg font-semibold">Needs attention</h2>
          <Link to="/admin/reports" className="flex items-center justify-between rounded-xl bg-paper-2 p-3 hover:bg-line"><span>Open reports</span><Badge tone={d.openReports ? 'danger' : 'ok'}>{d.openReports}</Badge></Link>
          <Link to="/admin/users" className="flex items-center justify-between rounded-xl bg-paper-2 p-3 hover:bg-line"><span>Suspended or banned users</span><Badge>{d.suspendedUsers}</Badge></Link>
          <div className="flex items-center justify-between rounded-xl bg-paper-2 p-3"><span>Cancelled rides</span><Badge>{d.cancelledRides}</Badge></div>
          <p className="text-[12px] text-ink-500">Savings estimate: for each completed ride with n riders, about fare × n ÷ (n + 1) that would otherwise have been paid on separate trips. It’s a rough indicator, not accounting.</p>
        </section>
      </div>
    </div>
  )
}

function Users() {
  const qc = useQueryClient()
  const toast = useToast()
  const [search, setSearch] = useState('')
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')
  const [page, setPage] = useState(0)
  const [action, setAction] = useState<{ user: AdminUser; kind: 'suspend' | 'ban' } | null>(null)
  const [days, setDays] = useState(7)
  const [reason, setReason] = useState('')
  const q = useQuery({
    queryKey: ['admin', 'users', query, status, page],
    queryFn: () => api<Page<AdminUser>>(`/admin/users?page=${page}&size=20${query ? `&q=${encodeURIComponent(query)}` : ''}${status ? `&status=${status}` : ''}`),
    placeholderData: keepPreviousData,
  })
  const mut = useMutation({
    mutationFn: ({ path, body }: { path: string; body?: unknown; msg: string }) => api(path, { method: 'POST', body }),
    onSuccess: (_r, v) => {
      toast(v.msg)
      setAction(null)
      setReason('')
      qc.invalidateQueries({ queryKey: ['admin'] })
    },
    onError: (err) => toast(errorMessage(err), 'error'),
  })
  return (
    <div>
      <form className="mb-4 flex flex-wrap items-end gap-3" onSubmit={(e) => { e.preventDefault(); setQuery(search.trim()); setPage(0) }}>
        <div className="min-w-60 flex-1"><TextInput label="Search by name or email" value={search} onChange={(e) => setSearch(e.target.value)} /></div>
        <div className="w-40">
          <SelectInput label="Status" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0) }}>
            <option value="">All</option>
            <option value="ACTIVE">Active</option>
            <option value="SUSPENDED">Suspended</option>
            <option value="BANNED">Banned</option>
          </SelectInput>
        </div>
        <Button type="submit" icon={<Search className="size-4" />}>Search</Button>
      </form>
      {q.isLoading ? <Skeleton className="h-64" /> : q.isError ? <ErrorState message={errorMessage(q.error)} /> : (
        <div className="card overflow-x-auto">
          <table className="w-full min-w-[760px] text-[14px]">
            <thead className="border-b border-line text-left text-[12px] uppercase tracking-wide text-ink-500">
              <tr><th className="p-3">Student</th><th className="p-3">Status</th><th className="p-3">Rides</th><th className="p-3">Joined</th><th className="p-3 text-right">Actions</th></tr>
            </thead>
            <tbody className="divide-y divide-line">
              {q.data!.items.map((u) => (
                <tr key={u.id}>
                  <td className="p-3">
                    <p className="font-medium">{u.fullName} {u.role === 'ADMIN' && <Badge tone="dark">admin</Badge>}</p>
                    <p className="text-[13px] text-ink-500">{u.email}{u.department && ` · ${u.department}`}</p>
                  </td>
                  <td className="p-3">
                    <Badge tone={u.status === 'ACTIVE' ? 'ok' : 'danger'}>{u.status.toLowerCase()}</Badge>
                    {u.suspendedUntil && u.status === 'SUSPENDED' && <p className="mt-1 text-[12px] text-ink-500">until {formatDateTime(u.suspendedUntil)}</p>}
                    <p className="mt-1 text-[12px] text-ink-500">{u.verificationLevel === 'INSTITUTION_VERIFIED' ? 'SRM verified' : u.emailVerified ? 'Email verified' : 'Unverified'}</p>
                  </td>
                  <td className="p-3"><Stars value={u.rating} /><p className="text-[12px] text-ink-500">{u.ridesCompleted} done · {u.ridesCancelled} cancelled</p></td>
                  <td className="p-3 text-ink-500">{relativeTime(u.createdAt)}</td>
                  <td className="p-3">
                    {u.role !== 'ADMIN' && (
                      <div className="flex flex-wrap justify-end gap-1">
                        {u.emailVerified && u.verificationLevel !== 'INSTITUTION_VERIFIED' && (
                          <Button size="sm" variant="ghost" onClick={() => mut.mutate({ path: `/admin/users/${u.id}/verify`, msg: `${u.fullName} marked as SRM verified.` })}>Verify</Button>
                        )}
                        {u.status === 'ACTIVE' ? (
                          <>
                            <Button size="sm" variant="secondary" onClick={() => setAction({ user: u, kind: 'suspend' })}>Suspend</Button>
                            <Button size="sm" variant="ghost" className="text-danger" onClick={() => setAction({ user: u, kind: 'ban' })}>Ban</Button>
                          </>
                        ) : (
                          <Button size="sm" variant="secondary" onClick={() => mut.mutate({ path: `/admin/users/${u.id}/reinstate`, msg: `${u.fullName} reinstated.` })}>Reinstate</Button>
                        )}
                      </div>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {q.data!.items.length === 0 && <EmptyState title="No users found" />}
        </div>
      )}
      {q.data && <Pager page={page} totalPages={q.data.totalPages} onChange={setPage} />}
      <Modal
        open={!!action}
        onClose={() => setAction(null)}
        title={action?.kind === 'ban' ? `Ban ${action.user.fullName}?` : `Suspend ${action?.user.fullName ?? ''}`}
        footer={
          <>
            <Button variant="ghost" onClick={() => setAction(null)}>Cancel</Button>
            <Button
              variant="danger"
              loading={mut.isPending}
              onClick={() =>
                action &&
                mut.mutate(
                  action.kind === 'ban'
                    ? { path: `/admin/users/${action.user.id}/ban`, body: { reason: reason || undefined }, msg: `${action.user.fullName} banned.` }
                    : { path: `/admin/users/${action.user.id}/suspend`, body: { days, reason: reason || undefined }, msg: `${action.user.fullName} suspended for ${days} days.` },
                )
              }
            >
              {action?.kind === 'ban' ? 'Ban user' : 'Suspend'}
            </Button>
          </>
        }
      >
        <div className="space-y-3">
          <Notice tone="warn">They’ll be signed out immediately and their open rides and requests stay as they are for you to review.</Notice>
          {action?.kind === 'suspend' && (
            <SelectInput label="Duration" value={days} onChange={(e) => setDays(Number(e.target.value))}>
              {[1, 3, 7, 14, 30, 90].map((d) => <option key={d} value={d}>{d} days</option>)}
            </SelectInput>
          )}
          <TextArea label="Reason (recorded in the audit log)" maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />
        </div>
      </Modal>
    </div>
  )
}

function Reports() {
  const qc = useQueryClient()
  const toast = useToast()
  const [status, setStatus] = useState('OPEN')
  const [page, setPage] = useState(0)
  const [editing, setEditing] = useState<ReportItem | null>(null)
  const [next, setNext] = useState<ReportItem['status']>('RESOLVED')
  const [note, setNote] = useState('')
  const q = useQuery({ queryKey: ['admin', 'reports', status, page], queryFn: () => api<Page<ReportItem>>(`/admin/reports?page=${page}&size=20${status ? `&status=${status}` : ''}`) })
  const mut = useMutation({
    mutationFn: () => api(`/admin/reports/${editing!.id}`, { method: 'PATCH', body: { status: next, resolutionNote: note || undefined } }),
    onSuccess: () => {
      toast('Report updated.')
      setEditing(null)
      setNote('')
      qc.invalidateQueries({ queryKey: ['admin'] })
    },
  })
  return (
    <div>
      <div className="mb-4 flex gap-2">
        {['OPEN', 'IN_REVIEW', 'RESOLVED', 'DISMISSED', ''].map((s) => (
          <button key={s} onClick={() => { setStatus(s); setPage(0) }} aria-pressed={status === s} className={cn('chip px-3 py-1.5 text-[13px]', status === s ? 'bg-ink-900 text-paper' : 'bg-paper-2 text-ink-600')}>
            {s ? s.replace('_', ' ').toLowerCase() : 'all'}
          </button>
        ))}
      </div>
      {q.isLoading ? <Skeleton className="h-40" /> : q.isError ? <ErrorState message={errorMessage(q.error)} /> : q.data!.items.length === 0 ? (
        <div className="card"><EmptyState title="No reports here" body="Nothing in this queue." /></div>
      ) : (
        <ul className="space-y-3">
          {q.data!.items.map((r) => (
            <li key={r.id} className="card p-4">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <div>
                  <p className="font-semibold">{reportCategories[r.category]}</p>
                  <p className="text-[13px] text-ink-500">{r.reporterName} reported <strong className="text-ink-800">{r.reportedUserName}</strong> · {relativeTime(r.createdAt)}</p>
                </div>
                <Badge tone={r.status === 'OPEN' ? 'danger' : r.status === 'IN_REVIEW' ? 'warn' : 'neutral'}>{r.status.replace('_', ' ').toLowerCase()}</Badge>
              </div>
              <p className="mt-3 whitespace-pre-line text-[14px] text-ink-700">{r.description}</p>
              {r.resolutionNote && <p className="mt-2 text-[13px] text-ink-500">Note: {r.resolutionNote}</p>}
              <div className="mt-3 flex flex-wrap justify-end gap-2">
                {r.rideId && <Link to={`/rides/${r.rideId}`}><Button size="sm" variant="ghost">View ride</Button></Link>}
                <Link to={`/admin/users`}><Button size="sm" variant="ghost">Manage users</Button></Link>
                {(r.status === 'OPEN' || r.status === 'IN_REVIEW') && <Button size="sm" onClick={() => { setEditing(r); setNext(r.status === 'OPEN' ? 'IN_REVIEW' : 'RESOLVED') }}>Update</Button>}
              </div>
            </li>
          ))}
        </ul>
      )}
      {q.data && <Pager page={page} totalPages={q.data.totalPages} onChange={setPage} />}
      <Modal open={!!editing} onClose={() => setEditing(null)} title="Update report" footer={<><Button variant="ghost" onClick={() => setEditing(null)}>Cancel</Button><Button loading={mut.isPending} onClick={() => mut.mutate()}>Save</Button></>}>
        <div className="space-y-3">
          <SelectInput label="Status" value={next} onChange={(e) => setNext(e.target.value as ReportItem['status'])}>
            <option value="IN_REVIEW">In review</option>
            <option value="RESOLVED">Resolved</option>
            <option value="DISMISSED">Dismissed</option>
          </SelectInput>
          <TextArea label="Resolution note (visible to the reporter)" maxLength={1000} value={note} onChange={(e) => setNote(e.target.value)} />
          {mut.isError && <Notice tone="danger">{errorMessage(mut.error)}</Notice>}
        </div>
      </Modal>
    </div>
  )
}

function Rides() {
  const qc = useQueryClient()
  const toast = useToast()
  const [status, setStatus] = useState<RideStatus | ''>('')
  const [page, setPage] = useState(0)
  const [cancelling, setCancelling] = useState<RideSummary | null>(null)
  const [reason, setReason] = useState('')
  const q = useQuery({ queryKey: ['admin', 'rides', status, page], queryFn: () => api<Page<RideSummary>>(`/admin/rides?page=${page}&size=20${status ? `&status=${status}` : ''}`) })
  const mut = useMutation({
    mutationFn: () => api(`/admin/rides/${cancelling!.id}/cancel`, { method: 'POST', body: { reason: reason || undefined } }),
    onSuccess: () => {
      toast('Ride cancelled and members notified.')
      setCancelling(null)
      setReason('')
      qc.invalidateQueries({ queryKey: ['admin'] })
    },
  })
  return (
    <div>
      <div className="mb-4 w-48">
        <SelectInput label="Status" value={status} onChange={(e) => { setStatus(e.target.value as RideStatus | ''); setPage(0) }}>
          <option value="">All</option>
          {['OPEN', 'FULL', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'].map((s) => <option key={s} value={s}>{s.replace('_', ' ').toLowerCase()}</option>)}
        </SelectInput>
      </div>
      {q.isLoading ? <Skeleton className="h-40" /> : q.isError ? <ErrorState message={errorMessage(q.error)} /> : (
        <div className="card overflow-x-auto">
          <table className="w-full min-w-[720px] text-[14px]">
            <thead className="border-b border-line text-left text-[12px] uppercase tracking-wide text-ink-500">
              <tr><th className="p-3">Route</th><th className="p-3">Host</th><th className="p-3">Departure</th><th className="p-3">Status</th><th className="p-3" /></tr>
            </thead>
            <tbody className="divide-y divide-line">
              {q.data!.items.map((r) => (
                <tr key={r.id}>
                  <td className="p-3"><Link to={`/rides/${r.id}`} className="font-medium hover:underline">{r.origin.name} → {r.destination.name}</Link><p className="text-[12px] text-ink-500">{r.seatsAvailable}/{r.totalSeats} seats · {rupees(r.estimatedFare)}</p></td>
                  <td className="p-3">{r.host.fullName}</td>
                  <td className="p-3 text-ink-600">{formatDateTime(r.departureTime)}</td>
                  <td className="p-3"><StatusBadge status={r.status} /></td>
                  <td className="p-3 text-right">{['OPEN', 'FULL'].includes(r.status) && <Button size="sm" variant="ghost" className="text-danger" onClick={() => setCancelling(r)}>Cancel</Button>}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {q.data!.items.length === 0 && <EmptyState title="No rides" />}
        </div>
      )}
      {q.data && <Pager page={page} totalPages={q.data.totalPages} onChange={setPage} />}
      <Modal open={!!cancelling} onClose={() => setCancelling(null)} title="Cancel ride as admin" footer={<><Button variant="ghost" onClick={() => setCancelling(null)}>Keep</Button><Button variant="danger" loading={mut.isPending} onClick={() => mut.mutate()}>Cancel ride</Button></>}>
        <TextArea label="Reason (shared with members and audit log)" maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />
      </Modal>
    </div>
  )
}

function Reviews() {
  const qc = useQueryClient()
  const toast = useToast()
  const [page, setPage] = useState(0)
  const q = useQuery({ queryKey: ['admin', 'reviews', page], queryFn: () => api<Page<Review>>(`/admin/reviews?page=${page}&size=20`) })
  const mut = useMutation({
    mutationFn: (r: Review) => api(`/admin/reviews/${r.id}/hide?hidden=${!r.hidden}`, { method: 'POST' }),
    onSuccess: () => {
      toast('Review updated.')
      qc.invalidateQueries({ queryKey: ['admin', 'reviews'] })
    },
  })
  return (
    <div>
      {q.isLoading ? <Skeleton className="h-40" /> : q.isError ? <ErrorState message={errorMessage(q.error)} /> : q.data!.items.length === 0 ? (
        <div className="card"><EmptyState title="No reviews yet" /></div>
      ) : (
        <ul className="card divide-y divide-line">
          {q.data!.items.map((r) => (
            <li key={r.id} className={cn('flex items-start gap-3 p-4', r.hidden && 'opacity-60')}>
              <div className="min-w-0 flex-1">
                <p className="text-[14px]"><strong>{r.reviewerName}</strong> → <strong>{r.revieweeName}</strong> <Stars value={r.rating} /></p>
                {r.comment && <p className="mt-1 text-[14px] text-ink-700">{r.comment}</p>}
                <p className="mt-1 text-[12px] text-ink-400">{relativeTime(r.createdAt)}{r.hidden && ' · hidden'}</p>
              </div>
              <Button size="sm" variant="secondary" loading={mut.isPending && mut.variables?.id === r.id} onClick={() => mut.mutate(r)}>{r.hidden ? 'Restore' : 'Hide'}</Button>
            </li>
          ))}
        </ul>
      )}
      {q.data && <Pager page={page} totalPages={q.data.totalPages} onChange={setPage} />}
    </div>
  )
}

function AuditLog() {
  const [page, setPage] = useState(0)
  const q = useQuery({ queryKey: ['admin', 'audit', page], queryFn: () => api<Page<Audit>>(`/admin/audit-logs?page=${page}&size=30`) })
  return (
    <div>
      {q.isLoading ? <Skeleton className="h-40" /> : q.isError ? <ErrorState message={errorMessage(q.error)} /> : q.data!.items.length === 0 ? (
        <div className="card"><EmptyState title="No admin actions yet" /></div>
      ) : (
        <ul className="card divide-y divide-line">
          {q.data!.items.map((a) => (
            <li key={a.id} className="p-3 text-[14px]">
              <p><strong>{a.adminName}</strong> · <code className="rounded bg-paper-2 px-1.5 py-0.5 text-[12px]">{a.action}</code> on {a.targetType.toLowerCase()}</p>
              {a.details && <p className="mt-0.5 text-[13px] text-ink-500">{a.details}</p>}
              <p className="mt-0.5 text-[12px] text-ink-400">{formatDateTime(a.createdAt)}</p>
            </li>
          ))}
        </ul>
      )}
      {q.data && <Pager page={page} totalPages={q.data.totalPages} onChange={setPage} />}
    </div>
  )
}
