import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { Logo } from '@/components/Logo'

export function AuthLayout({ title, subtitle, children, footer }: { title: string; subtitle?: ReactNode; children: ReactNode; footer?: ReactNode }) {
  return (
    <div className="grid min-h-dvh lg:grid-cols-[1fr_1.1fr]">
      <aside className="dark-surface relative hidden overflow-hidden bg-ink-900 p-10 text-paper lg:flex lg:flex-col">
        <Link to="/" aria-label="Ride Finder home"><Logo light /></Link>
        <div className="mt-auto max-w-md">
          <p className="font-display text-4xl font-semibold leading-[1.1]">
            Same direction.<br />
            <span className="text-signal-400">Shared fare.</span>
          </p>
          <p className="mt-4 text-[15px] text-ink-300">
            Ride Finder matches SRM students whose routes overlap, even when you aren’t going to exactly the same place.
          </p>
        </div>
        <svg className="absolute -right-24 top-24 opacity-30" width="520" height="520" viewBox="0 0 520 520" aria-hidden>
          <path d="M40 470 C 140 300, 220 360, 300 220 S 460 90, 500 40" stroke="#C8F25C" strokeWidth="3" fill="none" strokeDasharray="2 12" strokeLinecap="round" />
          <path d="M20 380 C 160 330, 240 240, 330 200" stroke="#F6F3EC" strokeWidth="2" fill="none" />
          <circle cx="300" cy="220" r="8" fill="#C8F25C" />
        </svg>
      </aside>
      <section className="flex flex-col px-5 py-8 sm:px-10">
        <Link to="/" className="mb-10 lg:hidden" aria-label="Ride Finder home"><Logo /></Link>
        <div className="mx-auto my-auto w-full max-w-md">
          <h1 className="text-3xl font-semibold">{title}</h1>
          {subtitle && <p className="mt-2 text-[15px] text-ink-500">{subtitle}</p>}
          <div className="mt-8">{children}</div>
          {footer && <div className="mt-8 text-center text-[14px] text-ink-500">{footer}</div>}
        </div>
      </section>
    </div>
  )
}
