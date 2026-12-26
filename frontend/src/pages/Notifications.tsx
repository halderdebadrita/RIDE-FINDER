import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useInfiniteQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Bell, CheckCheck } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { relativeTime } from '@/lib/format'
import type { Notification, Page } from '@/lib/types'
import { Button, EmptyState, ErrorState, PageHeader, Skeleton, cn } from '@/components/ui'

export default function Notifications() {
  const qc = useQueryClient()
  const navigate = useNavigate()
  const [unreadOnly, setUnreadOnly] = useState(false)
  const q = useInfiniteQuery({
    queryKey: ['notifications', 'list', unreadOnly],
    queryFn: ({ pageParam }) => api<Page<Notification>>(`/notifications?page=${pageParam}&size=20&unread=${unreadOnly}`),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
  })
  const readAll = useMutation({
    mutationFn: () => api('/notifications/read-all', { method: 'POST' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['notifications'] }),
  })
  async function open(n: Notification) {
    if (!n.read) {
      await api(`/notifications/${n.id}/read`, { method: 'PATCH', body: { read: true } }).catch(() => {})
      qc.invalidateQueries({ queryKey: ['notifications'] })
    }
    if (n.link) navigate(n.link)
  }
  const items = q.data?.pages.flatMap((p) => p.items) ?? []
  return (
    <div className="mx-auto max-w-2xl">
      <PageHeader title="Notifications" action={<Button size="sm" variant="secondary" icon={<CheckCheck className="size-4" />} loading={readAll.isPending} onClick={() => readAll.mutate()}>Mark all read</Button>} />
      <div className="mb-4 flex gap-2">
        {[false, true].map((u) => (
          <button key={String(u)} onClick={() => setUnreadOnly(u)} aria-pressed={unreadOnly === u} className={cn('chip px-3 py-1.5 text-[13px]', unreadOnly === u ? 'bg-ink-900 text-paper' : 'bg-paper-2 text-ink-600')}>
            {u ? 'Unread' : 'All'}
          </button>
        ))}
      </div>
      {q.isLoading ? (
        <Skeleton className="h-60" />
      ) : q.isError ? (
        <ErrorState message={errorMessage(q.error)} onRetry={() => q.refetch()} />
      ) : items.length === 0 ? (
        <div className="card"><EmptyState icon={<Bell className="size-6" />} title={unreadOnly ? 'No unread notifications' : 'No notifications yet'} body="Ride requests, approvals, messages and alerts show up here." /></div>
      ) : (
        <ul className="card divide-y divide-line overflow-hidden">
          {items.map((n) => (
            <li key={n.id}>
              <button onClick={() => open(n)} className={cn('flex w-full gap-3 p-4 text-left hover:bg-paper-2', !n.read && 'bg-signal-300/15')}>
                <span className={cn('mt-1.5 size-2 shrink-0 rounded-full', n.read ? 'bg-transparent' : 'bg-signal-500')} aria-hidden />
                <span className="min-w-0 flex-1">
                  <span className="block text-[15px] font-medium">{n.title}{!n.read && <span className="sr-only"> (unread)</span>}</span>
                  <span className="mt-0.5 block text-[14px] text-ink-600">{n.body}</span>
                  <span className="mt-1 block text-[12px] text-ink-400">{relativeTime(n.createdAt)}</span>
                </span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {q.hasNextPage && (
        <div className="mt-4 text-center"><Button variant="secondary" loading={q.isFetchingNextPage} onClick={() => q.fetchNextPage()}>Load more</Button></div>
      )}
    </div>
  )
}
