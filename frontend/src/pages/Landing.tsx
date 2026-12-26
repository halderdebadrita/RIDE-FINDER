import { Link } from 'react-router-dom'
import { ArrowRight, BadgeCheck, IndianRupee, MessagesSquare, Route, ShieldCheck, Split } from 'lucide-react'
import { Logo } from '@/components/Logo'

const steps = [
  { icon: Route, title: 'Tell us your trip', body: 'Where you’re starting, where you’re headed and roughly when.' },
  { icon: Split, title: 'See overlapping rides', body: 'We match students whose routes overlap with yours, not just exact matches, and explain why.' },
  { icon: MessagesSquare, title: 'Request, chat, ride', body: 'The host approves you, you coordinate in a private group chat, and everyone shares the fare.' },
]

export default function Landing() {
  return (
    <div className="min-h-dvh">
      <section className="dark-surface relative overflow-hidden bg-ink-900 text-paper">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-5 py-5">
          <Logo light />
          <div className="flex items-center gap-2">
            <Link to="/login" className="rounded-xl px-4 py-2 text-[15px] font-semibold text-paper hover:bg-white/10">Sign in</Link>
            <Link to="/register" className="hidden rounded-xl bg-signal-400 px-4 py-2 text-[15px] font-semibold text-ink-950 hover:bg-signal-300 sm:inline-flex">Join with SRM email</Link>
          </div>
        </div>
        <div className="mx-auto grid max-w-6xl gap-10 px-5 pb-20 pt-10 lg:grid-cols-[1.1fr_1fr] lg:pb-28 lg:pt-16">
          <div>
            <p className="chip mb-5 bg-white/10 text-signal-300"><BadgeCheck className="size-3.5" /> For SRMIST Kattankulathur students</p>
            <h1 className="font-display text-[44px] font-semibold leading-[1.02] sm:text-6xl">
              Your route already<br />has company.
            </h1>
            <p className="mt-5 max-w-lg text-[17px] text-ink-300">
              Ride Finder pairs SRM students travelling the same way, so a solo ₹1,100 airport cab becomes a shared one. You don’t need the exact same destination, just a route that overlaps.
            </p>
            <div className="mt-8 flex flex-wrap gap-3">
              <Link to="/register" className="inline-flex h-12 items-center gap-2 rounded-xl bg-signal-400 px-5 font-semibold text-ink-950 hover:bg-signal-300">
                Get started <ArrowRight className="size-4" />
              </Link>
              <Link to="/login" className="inline-flex h-12 items-center rounded-xl border border-white/20 px-5 font-semibold hover:bg-white/5">I have an account</Link>
            </div>
          </div>
          <MatchIllustration />
        </div>
      </section>

      <section className="mx-auto max-w-6xl px-5 py-16">
        <h2 className="text-3xl font-semibold">How it works</h2>
        <div className="mt-8 grid gap-4 md:grid-cols-3">
          {steps.map((s, i) => (
            <div key={s.title} className="card p-6">
              <div className="flex items-center gap-3">
                <span className="flex size-10 items-center justify-center rounded-xl bg-ink-900 text-signal-400"><s.icon className="size-5" /></span>
                <span className="font-display text-sm font-semibold text-ink-400">0{i + 1}</span>
              </div>
              <h3 className="mt-4 text-lg font-semibold">{s.title}</h3>
              <p className="mt-1.5 text-[15px] text-ink-500">{s.body}</p>
            </div>
          ))}
        </div>
      </section>

      <section className="mx-auto grid max-w-6xl gap-4 px-5 pb-20 md:grid-cols-2">
        <div className="card p-6">
          <IndianRupee className="size-6" />
          <h3 className="mt-3 text-lg font-semibold">Fair, distance-based splits</h3>
          <p className="mt-1.5 text-[15px] text-ink-500">Each stretch of the trip is shared by whoever is on board for it. Riding half the way means paying for half the way, and the shares always add up to the fare.</p>
        </div>
        <div className="card p-6">
          <ShieldCheck className="size-6" />
          <h3 className="mt-3 text-lg font-semibold">Built for student safety</h3>
          <p className="mt-1.5 text-[15px] text-ink-500">Verified SRM accounts only, women-only rides, trip-share links for people you trust, blocking and reporting reviewed by moderators.</p>
        </div>
      </section>

      <footer className="border-t border-line py-8 text-center text-[13px] text-ink-500">
        Ride Finder is a student cost-sharing tool, not a taxi service. Always use your own judgement when travelling.
      </footer>
    </div>
  )
}

function MatchIllustration() {
  return (
    <div className="relative mx-auto w-full max-w-md" aria-hidden>
      <div className="rounded-3xl border border-white/10 bg-ink-800 p-5">
        <svg viewBox="0 0 400 260" className="w-full">
          <path d="M30 230 C 110 200, 150 150, 220 120 S 340 50, 375 30" stroke="#F6F3EC" strokeWidth="5" fill="none" strokeLinecap="round" />
          <path d="M70 212 C 140 180, 170 140, 220 120 S 300 80, 330 70" stroke="#C8F25C" strokeWidth="9" fill="none" strokeLinecap="round" opacity="0.9" />
          <path d="M330 70 L 352 110" stroke="#8A93A8" strokeWidth="3" strokeDasharray="4 6" fill="none" />
          <circle cx="30" cy="230" r="8" fill="#F6F3EC" />
          <circle cx="375" cy="30" r="8" fill="#F6F3EC" />
          <circle cx="70" cy="212" r="7" fill="#C8F25C" stroke="#0B1222" strokeWidth="3" />
          <circle cx="352" cy="110" r="7" fill="#C8F25C" stroke="#0B1222" strokeWidth="3" />
          <text x="44" y="252" fill="#B7BDCA" fontSize="12">Potheri</text>
          <text x="318" y="20" fill="#B7BDCA" fontSize="12">Airport</text>
          <text x="84" y="200" fill="#DCF98F" fontSize="12">Estancia</text>
          <text x="300" y="130" fill="#DCF98F" fontSize="12">Guindy</text>
        </svg>
        <div className="mt-3 flex items-center justify-between rounded-2xl bg-ink-900 px-4 py-3">
          <div>
            <p className="text-[13px] text-ink-400">Match score</p>
            <p className="font-display text-2xl font-semibold text-signal-400">82 · Good</p>
          </div>
          <div className="text-right">
            <p className="text-[13px] text-ink-400">Your share</p>
            <p className="font-display text-2xl font-semibold">₹310</p>
          </div>
        </div>
        <p className="mt-3 text-[13px] text-ink-400">Shares 22 km of the route · 1 km to pickup · leaves 15 min later than you</p>
      </div>
    </div>
  )
}
