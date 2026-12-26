import { useQuery } from '@tanstack/react-query'
import { api } from '@/lib/api'
import { relativeTime } from '@/lib/format'
import type { Page, Review } from '@/lib/types'
import { Avatar, Skeleton, Stars } from './ui'

export function ReviewList({ userId }: { userId: string }) {
  const q = useQuery({ queryKey: ['reviews', userId], queryFn: () => api<Page<Review>>(`/users/${userId}/reviews?size=20`) })
  if (q.isLoading) return <Skeleton className="h-24" />
  if (!q.data?.items.length) return <p className="text-[14px] text-ink-500">No reviews yet.</p>
  return (
    <ul className="divide-y divide-line">
      {q.data.items.map((r) => (
        <li key={r.id} className="flex gap-3 py-3">
          <Avatar name={r.reviewerName} url={r.reviewerAvatarUrl} size={32} />
          <div className="min-w-0 flex-1">
            <div className="flex items-center justify-between gap-2">
              <p className="text-[14px] font-medium">{r.reviewerName}</p>
              <span className="text-[12px] text-ink-400">{relativeTime(r.createdAt)}</span>
            </div>
            <Stars value={r.rating} />
            {r.comment && <p className="mt-1 text-[14px] text-ink-700">{r.comment}</p>}
          </div>
        </li>
      ))}
    </ul>
  )
}
