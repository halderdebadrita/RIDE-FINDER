import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { BadgeCheck, MapPinned, Phone, Share2, ShieldCheck, UserX, Venus } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { relativeTime } from '@/lib/format'
import type { ReportItem } from '@/lib/types'
import { reportCategories } from '@/components/ReportModal'
import { Avatar, Badge, Button, PageHeader, Skeleton } from '@/components/ui'
import { useToast } from '@/components/Toast'

const tips = [
  { icon: BadgeCheck, title: 'Check who you’re riding with', body: 'Every account uses a verified SRM email. Look at ratings, reviews and reliability before accepting or requesting.' },
  { icon: MapPinned, title: 'Meet in public places', body: 'Use campus gates, stations and busy landmarks as pickup points, especially at night.' },
  { icon: Share2, title: 'Share your trip', body: 'From a ride page, create a time-limited link with route and timing for someone you trust. It isn’t live tracking.' },
  { icon: Venus, title: 'Women-only rides', body: 'Women can host rides that only other women can see and join. The rule is enforced by the server, not just hidden.' },
]

export default function Safety() {
  const qc = useQueryClient()
  const toast = useToast()
  const reports = useQuery({ queryKey: ['reports', 'mine'], queryFn: () => api<ReportItem[]>('/reports/mine') })
  const blocks = useQuery({ queryKey: ['blocks'], queryFn: () => api<{ userId: string; fullName: string; avatarUrl?: string; blockedAt: string }[]>('/blocks') })
  const unblock = useMutation({
    mutationFn: (id: string) => api(`/blocks/${id}`, { method: 'DELETE' }),
    onSuccess: () => {
      toast('Unblocked.')
      qc.invalidateQueries({ queryKey: ['blocks'] })
    },
    onError: (err) => toast(errorMessage(err), 'error'),
  })

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <PageHeader title="Safety centre" subtitle="Tools and guidance for travelling with other students." />
      <section className="dark-surface rounded-3xl bg-ink-900 p-5 text-paper">
        <div className="flex items-start gap-3">
          <Phone className="mt-0.5 size-5 shrink-0 text-signal-400" />
          <div>
            <p className="font-semibold">In an emergency, call 112 first.</p>
            <p className="mt-1 text-[14px] text-ink-300">Women’s helpline: 181 · Police: 100 · Ambulance: 108. Ride Finder can’t dispatch help or track vehicles.</p>
            <div className="mt-3 flex flex-wrap gap-2">
              <a href="tel:112" className="chip bg-signal-400 px-3 py-1.5 text-ink-950">Call 112</a>
              <a href="tel:181" className="chip bg-white/10 px-3 py-1.5 text-paper">Call 181</a>
            </div>
          </div>
        </div>
      </section>
      <section className="grid gap-3 sm:grid-cols-2">
        {tips.map((t) => (
          <div key={t.title} className="card p-4">
            <t.icon className="size-5" />
            <p className="mt-2 font-semibold">{t.title}</p>
            <p className="mt-1 text-[14px] text-ink-500">{t.body}</p>
          </div>
        ))}
      </section>
      <section className="card p-5">
        <div className="flex items-center gap-2"><ShieldCheck className="size-5" /><h2 className="text-lg font-semibold">Your reports</h2></div>
        <p className="mt-0.5 text-[14px] text-ink-500">To report someone, use “Report or block” on their profile or ride. Moderators review every report.</p>
        <div className="mt-3">
          {reports.isLoading ? <Skeleton className="h-14" /> : reports.data?.length === 0 ? (
            <p className="text-[14px] text-ink-500">You haven’t reported anyone.</p>
          ) : (
            <ul className="divide-y divide-line">
              {reports.data?.map((r) => (
                <li key={r.id} className="flex items-start justify-between gap-3 py-3">
                  <div className="min-w-0">
                    <p className="text-[15px] font-medium">{reportCategories[r.category]} · {r.reportedUserName}</p>
                    <p className="line-clamp-2 text-[13px] text-ink-500">{r.description}</p>
                    {r.resolutionNote && <p className="mt-1 text-[13px] text-ink-700">Moderator: {r.resolutionNote}</p>}
                    <p className="mt-0.5 text-[12px] text-ink-400">{relativeTime(r.createdAt)}</p>
                  </div>
                  <Badge tone={r.status === 'RESOLVED' ? 'ok' : r.status === 'DISMISSED' ? 'neutral' : 'warn'}>{r.status.replace('_', ' ').toLowerCase()}</Badge>
                </li>
              ))}
            </ul>
          )}
        </div>
      </section>
      <section className="card p-5">
        <div className="flex items-center gap-2"><UserX className="size-5" /><h2 className="text-lg font-semibold">Blocked people</h2></div>
        <p className="mt-0.5 text-[14px] text-ink-500">You won’t see each other’s rides and can’t request each other’s seats.</p>
        <div className="mt-3">
          {blocks.isLoading ? <Skeleton className="h-14" /> : blocks.data?.length === 0 ? (
            <p className="text-[14px] text-ink-500">You haven’t blocked anyone.</p>
          ) : (
            <ul className="divide-y divide-line">
              {blocks.data?.map((b) => (
                <li key={b.userId} className="flex items-center gap-3 py-2.5">
                  <Avatar name={b.fullName} url={b.avatarUrl} size={32} />
                  <span className="flex-1 font-medium">{b.fullName}</span>
                  <Button size="sm" variant="secondary" loading={unblock.isPending && unblock.variables === b.userId} onClick={() => unblock.mutate(b.userId)}>Unblock</Button>
                </li>
              ))}
            </ul>
          )}
        </div>
      </section>
      <p className="text-center text-[13px] text-ink-500">Ride Finder connects students who share costs on trips they’re already making. It isn’t a transport provider. <Link to="/my-rides" className="underline">Your rides</Link></p>
    </div>
  )
}
