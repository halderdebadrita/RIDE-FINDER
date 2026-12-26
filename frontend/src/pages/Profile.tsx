import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { Camera, Settings as SettingsIcon } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import type { Me } from '@/lib/types'
import { ReviewList } from '@/components/ReviewList'
import { Avatar, Button, Stars, VerifiedBadge } from '@/components/ui'
import { useToast } from '@/components/Toast'

export default function Profile() {
  const { user, setUser } = useAuth()
  const toast = useToast()
  const fileRef = useRef<HTMLInputElement>(null)
  const [uploading, setUploading] = useState(false)
  if (!user) return null

  async function upload(file: File) {
    if (file.size > 2 * 1024 * 1024) return toast('Photos must be under 2 MB.', 'error')
    const form = new FormData()
    form.append('file', file)
    setUploading(true)
    try {
      setUser(await api<Me>('/users/me/avatar', { form }))
      toast('Profile photo updated.')
    } catch (err) {
      toast(errorMessage(err), 'error')
    } finally {
      setUploading(false)
    }
  }

  const reliability = user.ridesCompleted + user.ridesCancelled === 0 ? null : Math.round((user.ridesCompleted / (user.ridesCompleted + user.ridesCancelled)) * 100)

  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <section className="card p-5 sm:p-6">
        <div className="flex flex-col items-center gap-4 text-center sm:flex-row sm:text-left">
          <div className="relative">
            <Avatar name={user.fullName} url={user.avatarUrl} size={96} />
            <button onClick={() => fileRef.current?.click()} disabled={uploading} className="absolute -bottom-1 -right-1 rounded-full border-2 border-card bg-ink-900 p-2 text-signal-400 hover:bg-ink-800" aria-label="Change profile photo">
              <Camera className="size-4" />
            </button>
            <input ref={fileRef} type="file" accept="image/png,image/jpeg,image/webp" className="sr-only" onChange={(e) => e.target.files?.[0] && upload(e.target.files[0])} />
          </div>
          <div className="flex-1">
            <h1 className="text-2xl font-semibold">{user.fullName}</h1>
            <p className="text-[15px] text-ink-500">{[user.department, user.yearOfStudy && `Year ${user.yearOfStudy}`].filter(Boolean).join(' · ')}</p>
            <div className="mt-2 flex flex-wrap items-center justify-center gap-2 sm:justify-start">
              <VerifiedBadge level={user.verificationLevel} />
              <Stars value={user.rating} />
              {user.ratingCount > 0 && <span className="text-[13px] text-ink-500">({user.ratingCount})</span>}
            </div>
          </div>
          <Link to="/settings"><Button variant="secondary" size="sm" icon={<SettingsIcon className="size-4" />}>Edit profile</Button></Link>
        </div>
        {user.bio && <p className="mt-5 text-[15px] text-ink-700">{user.bio}</p>}
        <dl className="mt-5 grid grid-cols-3 gap-2 rounded-xl bg-paper-2 p-3 text-center">
          <div><dt className="text-[12px] text-ink-500">Rides completed</dt><dd className="text-lg font-semibold">{user.ridesCompleted}</dd></div>
          <div><dt className="text-[12px] text-ink-500">Cancellations</dt><dd className="text-lg font-semibold">{user.ridesCancelled}</dd></div>
          <div><dt className="text-[12px] text-ink-500">Reliability</dt><dd className="text-lg font-semibold">{reliability === null ? '—' : `${reliability}%`}</dd></div>
        </dl>
        {user.verificationLevel !== 'INSTITUTION_VERIFIED' && (
          <p className="mt-4 text-[13px] text-ink-500">Your SRM email is verified. The “SRM verified” badge is added by the Ride Finder team after an ID check.</p>
        )}
      </section>
      <section className="card p-5">
        <h2 className="mb-2 text-lg font-semibold">What co-riders say</h2>
        <ReviewList userId={user.id} />
      </section>
    </div>
  )
}
