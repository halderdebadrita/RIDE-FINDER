import { Link } from 'react-router-dom'
import { Logo } from '@/components/Logo'

export default function NotFound() {
  return (
    <div className="flex min-h-dvh flex-col items-center justify-center gap-4 px-6 text-center">
      <Logo />
      <h1 className="mt-6 font-display text-5xl font-semibold">404</h1>
      <p className="text-[15px] text-ink-500">This page took a wrong turn.</p>
      <Link to="/" className="rounded-xl bg-ink-900 px-5 py-3 font-semibold text-paper">Go home</Link>
    </div>
  )
}
