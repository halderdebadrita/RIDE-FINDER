import { useEffect, useId, useRef, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Building2, Loader2, MapPin, Plane, TrainFront, X } from 'lucide-react'
import { api } from '@/lib/api'
import type { Place, PlaceOption } from '@/lib/types'
import { cn } from './ui'

const icons: Record<string, typeof MapPin> = { CAMPUS: Building2, AIRPORT: Plane, STATION: TrainFront, TRANSIT: TrainFront }

function useDebounced<T>(value: T, ms: number) {
  const [v, setV] = useState(value)
  useEffect(() => {
    const t = setTimeout(() => setV(value), ms)
    return () => clearTimeout(t)
  }, [value, ms])
  return v
}

/**
 * Accessible combobox: curated SRM/Chennai places first, then OpenStreetMap search results.
 * Only a place picked from the list (with coordinates) can be submitted.
 */
export function PlacePicker({ label, value, onChange, error, placeholder }: { label: string; value: Place | null; onChange: (p: Place | null) => void; error?: string; placeholder?: string }) {
  const id = useId()
  const [text, setText] = useState(value?.name ?? '')
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(0)
  const boxRef = useRef<HTMLDivElement>(null)
  const inputRef = useRef<HTMLInputElement>(null)
  const q = useDebounced(text.trim(), 350)

  useEffect(() => setText(value?.name ?? ''), [value?.name])

  const popular = useQuery({ queryKey: ['places', 'popular'], queryFn: () => api<PlaceOption[]>('/places/popular'), staleTime: Infinity })
  const search = useQuery({
    queryKey: ['places', 'search', q],
    queryFn: () => api<PlaceOption[]>(`/places/search?q=${encodeURIComponent(q)}`),
    enabled: open && q.length >= 2 && q !== value?.name,
    staleTime: 5 * 60_000,
  })

  const options: PlaceOption[] =
    q.length >= 2 && q !== value?.name
      ? search.data ?? (popular.data ?? []).filter((p) => p.name.toLowerCase().includes(q.toLowerCase()))
      : popular.data ?? []

  useEffect(() => {
    const close = (e: MouseEvent) => boxRef.current && !boxRef.current.contains(e.target as Node) && setOpen(false)
    document.addEventListener('mousedown', close)
    return () => document.removeEventListener('mousedown', close)
  }, [])

  function choose(p: PlaceOption) {
    onChange({ name: p.name, location: p.location })
    setText(p.name)
    setOpen(false)
  }

  return (
    <div className="relative space-y-1.5" ref={boxRef}>
      <label htmlFor={id} className="label block">
        {label}
      </label>
      <div className="relative">
        <MapPin className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-400" aria-hidden />
        <input
          ref={inputRef}
          id={id}
          role="combobox"
          aria-expanded={open}
          aria-controls={`${id}-list`}
          aria-autocomplete="list"
          aria-invalid={!!error}
          autoComplete="off"
          placeholder={placeholder ?? 'Search a place'}
          className={cn('input pl-9 pr-9', error && 'border-danger')}
          value={text}
          onFocus={() => setOpen(true)}
          onChange={(e) => {
            setText(e.target.value)
            setOpen(true)
            setActive(0)
            if (value) onChange(null)
          }}
          onKeyDown={(e) => {
            if (e.key === 'ArrowDown') {
              e.preventDefault()
              setOpen(true)
              setActive((a) => Math.min(a + 1, options.length - 1))
            } else if (e.key === 'ArrowUp') {
              e.preventDefault()
              setActive((a) => Math.max(a - 1, 0))
            } else if (e.key === 'Enter' && open && options[active]) {
              e.preventDefault()
              choose(options[active])
            } else if (e.key === 'Escape') setOpen(false)
          }}
        />
        {search.isFetching ? (
          <Loader2 className="absolute right-3 top-1/2 size-4 -translate-y-1/2 animate-spin text-ink-400" aria-hidden />
        ) : text ? (
          <button type="button" aria-label={`Clear ${label}`} className="absolute right-2 top-1/2 -translate-y-1/2 rounded-md p-1 text-ink-400 hover:text-ink-900" onClick={() => { setText(''); onChange(null); setOpen(true); inputRef.current?.focus() }}>
            <X className="size-4" />
          </button>
        ) : null}
      </div>
      {error && <p className="text-[13px] text-danger" role="alert">{error}</p>}
      {open && (
        <ul id={`${id}-list`} role="listbox" className="absolute z-[950] mt-1 max-h-72 w-full overflow-y-auto rounded-2xl border border-line bg-card py-1 shadow-[var(--shadow-pop)]">
          {q.length < 2 && <li className="px-4 pb-1 pt-2 text-[12px] font-semibold uppercase tracking-wide text-ink-400">Popular around SRM</li>}
          {options.length === 0 && !search.isFetching && <li className="px-4 py-3 text-[14px] text-ink-500">No places found. Try a nearby landmark.</li>}
          {options.map((p, i) => {
            const Icon = icons[p.category] ?? MapPin
            return (
              <li
                key={`${p.name}-${p.location.lat}-${i}`}
                role="option"
                aria-selected={i === active}
                onMouseEnter={() => setActive(i)}
                onMouseDown={(e) => {
                  e.preventDefault()
                  choose(p)
                }}
                className={cn('flex cursor-pointer items-start gap-3 px-4 py-2.5', i === active && 'bg-paper-2')}
              >
                <Icon className="mt-0.5 size-4 shrink-0 text-ink-500" aria-hidden />
                <span className="min-w-0">
                  <span className="block truncate text-[14px] font-medium">{p.name}</span>
                  <span className="block truncate text-[12px] text-ink-500">{p.description}</span>
                </span>
              </li>
            )
          })}
          {search.isError && <li className="px-4 py-2 text-[13px] text-warn">Place search is unavailable right now, showing popular places.</li>}
        </ul>
      )}
    </div>
  )
}
