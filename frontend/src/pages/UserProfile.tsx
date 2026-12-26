import { useState } from 'react'
import { Navigate, useParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { Flag } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import type { PublicUser } from '@/lib/types'
import { ReportModal } from '@/components/ReportModal'
import { ReviewList } from '@/components/ReviewList'
import { Avatar, Button, ErrorState, Spinner, Stars, VerifiedBadge } from '@/components/ui'

export default function UserProfile() {
  const { id } = useParams()
  const { user } = useAuth()
  const [reporting, setReporting] = useState(false)
  const q = useQuery({ queryKey: ['user', id], queryFn: () => api<PublicUser>(`/users/${id}`), enabled: id !== user?.id })
  if (id === user?.id) return <Navigate to="/profile" replace />
  if (q.isLoading) return <Spinner />
  if (q.isError) return <ErrorState message={errorMessage(q.error)} />
  const u = q.data!
  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <section className="card p-5 sm:p-6">
        <div className="flex flex-col items-center gap-4 text-center sm:flex-row sm:text-left">
          <Avatar name={u.fullName} url={u.avatarUrl} size={88} />
          <div className="flex-1">
            <h1 className="text-2xl font-semibold">{u.fullName}</h1>
            <p className="text-[15px] text-ink-500">{[u.department, u.yearOfStudy && `Year ${u.yearOfStudy}`].filter(Boolean).join(' · ')}</p>
            <div className="mt-2 flex flex-wrap items-center justify-center gap-2 sm:justify-start">
              <VerifiedBadge level={u.verificationLevel} />
              <Stars value={u.rating} />
              {u.ratingCount > 0 && <span className="text-[13px] text-ink-500">({u.ratingCount} reviews)</span>}
            </div>
          </div>
          <Button variant="ghost" size="sm" icon={<Flag className="size-4" />} onClick={() => setReporting(true)}>Report or block</Button>
        </div>
        <dl className="mt-5 grid grid-cols-3 gap-2 rounded-xl bg-paper-2 p-3 text-center">
          <div><dt className="text-[12px] text-ink-500">Rides</dt><dd className="text-lg font-semibold">{u.ridesCompleted}</dd></div>
          <div><dt className="text-[12px] text-ink-500">Reliability</dt><dd className="text-lg font-semibold">{u.ridesCompleted + u.ridesCancelled === 0 ? '—' : `${Math.round(u.reliability * 100)}%`}</dd></div>
          <div><dt className="text-[12px] text-ink-500">Member since</dt><dd className="text-lg font-semibold">{new Date(u.memberSince).getFullYear()}</dd></div>
        </dl>
      </section>
      <section className="card p-5">
        <h2 className="mb-2 text-lg font-semibold">Reviews</h2>
        <ReviewList userId={u.id} />
      </section>
      {reporting && <ReportModal userId={u.id} userName={u.fullName} onClose={() => setReporting(false)} />}
    </div>
  )
}
