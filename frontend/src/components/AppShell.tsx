import { useEffect, useRef, useState } from 'react'
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Bell, Bookmark, Car, Compass, Home, LogOut, Plus, Settings as SettingsIcon, Shield, ShieldAlert, User } from 'lucide-react'
import { api } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { disconnectRealtime, subscribe } from '@/lib/realtime'
import { Avatar, cn } from './ui'
import { useToast } from './Toast'
import { Logo } from './Logo'

const primaryNav = [
  { to: '/dashboard', label: 'Home', icon: Home },
  { to: '/discover', label: 'Find a ride', icon: Compass },
  { to: '/rides/new', label: 'Offer a ride', icon: Plus },
  { to: '/my-rides', label: 'My rides', icon: Car },
  { to: '/saved-routes', label: 'Saved routes', icon: Bookmark },
]

export function AppShell() {
  const { user, logout } = useAuth()
  const qc = useQueryClient()
  const toast = useToast()
  const navigate = useNavigate()
  const location = useLocation()
  const [menuOpen, setMenuOpen] = useState(false)
  const menuRef = useRef<HTMLDivElement>(null)

  const unread = useQuery({
    queryKey: ['notifications', 'unread'],
    queryFn: () => api<{ count: number }>('/notifications/unread-count'),
    refetchInterval: 60_000,
  })

  // Live notifications over WebSocket; polling above is the fallback.
  useEffect(() => {
    const off = subscribe('/user/queue/notifications', (n) => {
      const note = n as { title?: string; rideId?: string }
      qc.invalidateQueries({ queryKey: ['notifications'] })
      qc.invalidateQueries({ queryKey: ['my-rides'] })
      if (note.rideId) qc.invalidateQueries({ queryKey: ['ride', note.rideId] })
      if (note.title) toast(note.title)
    })
    return () => {
      off()
    }
  }, [qc, toast])

  useEffect(() => setMenuOpen(false), [location.pathname])
  useEffect(() => {
    const close = (e: MouseEvent) => menuRef.current && !menuRef.current.contains(e.target as Node) && setMenuOpen(false)
    document.addEventListener('mousedown', close)
    return () => document.removeEventListener('mousedown', close)
  }, [])

  async function signOut() {
    disconnectRealtime()
    await logout()
    navigate('/login')
  }

  const count = unread.data?.count ?? 0
  if (!user) return null

  return (
    <div className="min-h-dvh">
      <header className="dark-surface sticky top-0 z-[900] bg-ink-900 text-paper">
        <div className="mx-auto flex h-16 max-w-6xl items-center gap-6 px-4">
          <Link to="/dashboard" aria-label="Ride Finder home">
            <Logo light />
          </Link>
          <nav className="hidden items-center gap-1 md:flex" aria-label="Main">
            {primaryNav.map((n) => (
              <NavLink
                key={n.to}
                to={n.to}
                end={n.to === '/dashboard'}
                className={({ isActive }) =>
                  cn('rounded-lg px-3 py-2 text-[14px] font-medium transition-colors', isActive ? 'bg-white/10 text-signal-400' : 'text-ink-300 hover:text-paper')
                }
              >
                {n.label}
              </NavLink>
            ))}
          </nav>
          <div className="ml-auto flex items-center gap-1">
            <Link to="/safety" className="hidden rounded-lg p-2 text-ink-300 hover:text-paper sm:block" aria-label="Safety centre" title="Safety centre">
              <Shield className="size-5" />
            </Link>
            <Link to="/notifications" className="relative rounded-lg p-2 text-ink-300 hover:text-paper" aria-label={`Notifications${count ? `, ${count} unread` : ''}`}>
              <Bell className="size-5" />
              {count > 0 && (
                <span className="absolute right-0.5 top-0.5 flex h-[18px] min-w-[18px] items-center justify-center rounded-full bg-signal-400 px-1 text-[11px] font-bold text-ink-950">
                  {count > 9 ? '9+' : count}
                </span>
              )}
            </Link>
            <div className="relative" ref={menuRef}>
              <button onClick={() => setMenuOpen((o) => !o)} className="ml-1 rounded-full p-0.5 ring-white/20 hover:ring-2" aria-haspopup="menu" aria-expanded={menuOpen} aria-label="Account menu">
                <Avatar name={user.fullName} url={user.avatarUrl} size={34} />
              </button>
              {menuOpen && (
                <div role="menu" className="absolute right-0 top-12 w-60 overflow-hidden rounded-2xl border border-line bg-card py-1.5 text-ink-900 shadow-[var(--shadow-pop)]">
                  <div className="border-b border-line px-4 pb-2.5 pt-1.5">
                    <p className="truncate font-semibold">{user.fullName}</p>
                    <p className="truncate text-[13px] text-ink-500">{user.email}</p>
                  </div>
                  <MenuLink to="/profile" icon={<User className="size-4" />}>Profile</MenuLink>
                  <MenuLink to="/settings" icon={<SettingsIcon className="size-4" />}>Settings</MenuLink>
                  <MenuLink to="/safety" icon={<Shield className="size-4" />}>Safety centre</MenuLink>
                  {user.role === 'ADMIN' && <MenuLink to="/admin" icon={<ShieldAlert className="size-4" />}>Admin</MenuLink>}
                  <button role="menuitem" onClick={signOut} className="flex w-full items-center gap-2.5 px-4 py-2.5 text-left text-[14px] text-danger hover:bg-paper-2">
                    <LogOut className="size-4" /> Sign out
                  </button>
                </div>
              )}
            </div>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-4 pb-28 pt-6 md:pb-12">
        <Outlet />
      </main>

      <nav aria-label="Main" className="safe-bottom fixed inset-x-0 bottom-0 z-[900] border-t border-line bg-card/95 backdrop-blur md:hidden">
        <div className="mx-auto grid max-w-md grid-cols-5">
          {primaryNav.map((n) => (
            <NavLink
              key={n.to}
              to={n.to}
              end={n.to === '/dashboard'}
              className={({ isActive }) => cn('flex flex-col items-center gap-0.5 pt-2 text-[11px] font-medium', isActive ? 'text-ink-900' : 'text-ink-400')}
            >
              {({ isActive }) => (
                <>
                  <span className={cn('flex h-7 w-12 items-center justify-center rounded-full transition-colors', isActive && 'bg-signal-400')}>
                    <n.icon className="size-[18px]" />
                  </span>
                  {n.label.replace('Find a ride', 'Find').replace('Offer a ride', 'Offer').replace('Saved routes', 'Saved')}
                </>
              )}
            </NavLink>
          ))}
        </div>
      </nav>
    </div>
  )
}

function MenuLink({ to, icon, children }: { to: string; icon: React.ReactNode; children: React.ReactNode }) {
  return (
    <Link role="menuitem" to={to} className="flex items-center gap-2.5 px-4 py-2.5 text-[14px] hover:bg-paper-2">
      {icon}
      {children}
    </Link>
  )
}
