export function Logo({ light, size = 'md' }: { light?: boolean; size?: 'md' | 'lg' }) {
  const s = size === 'lg' ? 36 : 28
  return (
    <span className="inline-flex items-center gap-2">
      <svg width={s} height={s} viewBox="0 0 64 64" aria-hidden>
        <rect width="64" height="64" rx="16" fill={light ? '#C8F25C' : '#0B1222'} />
        <path d="M18 42c0-12 8-20 20-20" stroke={light ? '#0B1222' : '#C8F25C'} strokeWidth="6" strokeLinecap="round" fill="none" />
        <circle cx="18" cy="44" r="5" fill={light ? '#0B1222' : '#F6F3EC'} />
        <circle cx="44" cy="22" r="5" fill={light ? '#0B1222' : '#C8F25C'} />
      </svg>
      <span className={`font-display font-semibold tracking-tight ${size === 'lg' ? 'text-2xl' : 'text-[19px]'} ${light ? 'text-paper' : 'text-ink-900'}`}>
        Ride Finder
      </span>
    </span>
  )
}
