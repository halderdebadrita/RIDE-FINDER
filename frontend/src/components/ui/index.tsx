import { forwardRef, useEffect, useId, type ButtonHTMLAttributes, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes } from 'react'
import { AlertTriangle, BadgeCheck, Loader2, ShieldCheck, X } from 'lucide-react'
import { initials } from '@/lib/format'
import type { VerificationLevel } from '@/lib/types'

export function cn(...parts: (string | false | null | undefined)[]) {
  return parts.filter(Boolean).join(' ')
}

type Variant = 'primary' | 'secondary' | 'ghost' | 'danger' | 'signal'
type Size = 'sm' | 'md' | 'lg'

const variants: Record<Variant, string> = {
  primary: 'bg-ink-900 text-paper hover:bg-ink-800 active:bg-ink-950 disabled:bg-ink-400',
  secondary: 'border border-line bg-card text-ink-900 hover:bg-paper-2 disabled:text-ink-400',
  ghost: 'text-ink-700 hover:bg-ink-900/5 disabled:text-ink-400',
  danger: 'bg-danger text-white hover:bg-danger/90 disabled:opacity-60',
  signal: 'bg-signal-400 text-ink-950 hover:bg-signal-300 disabled:opacity-60',
}
const sizes: Record<Size, string> = {
  sm: 'h-9 px-3 text-sm gap-1.5',
  md: 'h-11 px-4 text-[15px] gap-2',
  lg: 'h-12 px-5 text-base gap-2',
}

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: Variant
  size?: Size
  loading?: boolean
  icon?: ReactNode
  block?: boolean
}

export const Button = forwardRef<HTMLButtonElement, ButtonProps>(function Button(
  { variant = 'primary', size = 'md', loading, icon, block, className, children, disabled, type = 'button', ...rest },
  ref,
) {
  return (
    <button
      ref={ref}
      type={type}
      disabled={disabled || loading}
      className={cn(
        'inline-flex select-none items-center justify-center rounded-xl font-semibold transition-colors disabled:cursor-not-allowed',
        variants[variant],
        sizes[size],
        block && 'w-full',
        className,
      )}
      {...rest}
    >
      {loading ? <Loader2 className="size-4 animate-spin" aria-hidden /> : icon}
      {children}
    </button>
  )
})

export function Field({ label, error, hint, children, htmlFor }: { label: string; error?: string; hint?: string; children: ReactNode; htmlFor?: string }) {
  return (
    <div className="space-y-1.5">
      <label htmlFor={htmlFor} className="label block">
        {label}
      </label>
      {children}
      {error ? (
        <p className="text-[13px] text-danger" role="alert">
          {error}
        </p>
      ) : hint ? (
        <p className="text-[13px] text-ink-500">{hint}</p>
      ) : null}
    </div>
  )
}

export const TextInput = forwardRef<HTMLInputElement, InputHTMLAttributes<HTMLInputElement> & { label: string; error?: string; hint?: string }>(
  function TextInput({ label, error, hint, id, className, ...rest }, ref) {
    const auto = useId()
    const inputId = id ?? auto
    return (
      <Field label={label} error={error} hint={hint} htmlFor={inputId}>
        <input ref={ref} id={inputId} aria-invalid={!!error} className={cn('input', error && 'border-danger', className)} {...rest} />
      </Field>
    )
  },
)

export function SelectInput({ label, error, hint, id, children, ...rest }: SelectHTMLAttributes<HTMLSelectElement> & { label: string; error?: string; hint?: string }) {
  const auto = useId()
  const inputId = id ?? auto
  return (
    <Field label={label} error={error} hint={hint} htmlFor={inputId}>
      <select id={inputId} aria-invalid={!!error} className={cn('input appearance-none pr-8', error && 'border-danger')} {...rest}>
        {children}
      </select>
    </Field>
  )
}

export function TextArea({ label, error, hint, id, ...rest }: TextareaHTMLAttributes<HTMLTextAreaElement> & { label: string; error?: string; hint?: string }) {
  const auto = useId()
  const inputId = id ?? auto
  return (
    <Field label={label} error={error} hint={hint} htmlFor={inputId}>
      <textarea id={inputId} aria-invalid={!!error} rows={3} className={cn('input resize-y', error && 'border-danger')} {...rest} />
    </Field>
  )
}

export function Toggle({ checked, onChange, label, description, disabled }: { checked: boolean; onChange: (v: boolean) => void; label: string; description?: string; disabled?: boolean }) {
  const id = useId()
  return (
    <div className="flex items-start justify-between gap-4 py-2">
      <div>
        <label htmlFor={id} className="text-[15px] font-medium text-ink-900">
          {label}
        </label>
        {description && <p className="text-[13px] text-ink-500">{description}</p>}
      </div>
      <button
        id={id}
        type="button"
        role="switch"
        aria-checked={checked}
        disabled={disabled}
        onClick={() => onChange(!checked)}
        className={cn(
          'relative mt-0.5 h-6 w-11 shrink-0 rounded-full transition-colors disabled:opacity-50',
          checked ? 'bg-ink-900' : 'bg-ink-300',
        )}
      >
        <span className={cn('absolute top-0.5 size-5 rounded-full bg-white shadow transition-all', checked ? 'left-[22px]' : 'left-0.5')} />
      </button>
    </div>
  )
}

export function Avatar({ name, url, size = 40, className }: { name: string; url?: string; size?: number; className?: string }) {
  const style = { width: size, height: size, fontSize: Math.max(11, size * 0.36) }
  if (url) return <img src={url} alt="" style={style} className={cn('shrink-0 rounded-full object-cover', className)} />
  return (
    <span style={style} aria-hidden className={cn('inline-flex shrink-0 items-center justify-center rounded-full bg-ink-800 font-semibold text-signal-400', className)}>
      {initials(name)}
    </span>
  )
}

export function VerifiedBadge({ level, compact }: { level: VerificationLevel; compact?: boolean }) {
  if (level === 'UNVERIFIED') return null
  const inst = level === 'INSTITUTION_VERIFIED'
  const Icon = inst ? ShieldCheck : BadgeCheck
  const text = inst ? 'SRM verified' : 'SRM email'
  return (
    <span title={inst ? 'Verified by Ride Finder team' : 'Verified SRM email address'} className={cn('chip', inst ? 'bg-ink-900 text-signal-400' : 'bg-info-soft text-ink-700')}>
      <Icon className="size-3.5" aria-hidden />
      {!compact && text}
      {compact && <span className="sr-only">{text}</span>}
    </span>
  )
}

export function Badge({ tone = 'neutral', children, className }: { tone?: 'neutral' | 'ok' | 'warn' | 'danger' | 'dark' | 'signal'; children: ReactNode; className?: string }) {
  const tones = {
    neutral: 'bg-paper-2 text-ink-700',
    ok: 'bg-ok-soft text-ok',
    warn: 'bg-warn-soft text-warn',
    danger: 'bg-danger-soft text-danger',
    dark: 'bg-ink-900 text-paper',
    signal: 'bg-signal-400 text-ink-950',
  }
  return <span className={cn('chip', tones[tone], className)}>{children}</span>
}

export function Spinner({ label = 'Loading' }: { label?: string }) {
  return (
    <div className="flex items-center justify-center gap-2 py-10 text-ink-500" role="status">
      <Loader2 className="size-5 animate-spin" aria-hidden />
      <span className="text-sm">{label}…</span>
    </div>
  )
}

export function Skeleton({ className }: { className?: string }) {
  return <div className={cn('animate-pulse rounded-xl bg-ink-900/[0.06]', className)} />
}

export function EmptyState({ icon, title, body, action }: { icon?: ReactNode; title: string; body?: string; action?: ReactNode }) {
  return (
    <div className="flex flex-col items-center px-6 py-12 text-center">
      {icon && <div className="mb-4 flex size-14 items-center justify-center rounded-2xl bg-ink-900 text-signal-400">{icon}</div>}
      <h3 className="text-lg font-semibold">{title}</h3>
      {body && <p className="mt-1 max-w-sm text-[15px] text-ink-500">{body}</p>}
      {action && <div className="mt-5">{action}</div>}
    </div>
  )
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div className="card flex flex-col items-center gap-3 px-6 py-10 text-center" role="alert">
      <AlertTriangle className="size-6 text-danger" aria-hidden />
      <p className="text-[15px] text-ink-700">{message}</p>
      {onRetry && (
        <Button variant="secondary" size="sm" onClick={onRetry}>
          Try again
        </Button>
      )}
    </div>
  )
}

export function Notice({ tone = 'info', children }: { tone?: 'info' | 'warn' | 'danger' | 'ok'; children: ReactNode }) {
  const tones = { info: 'bg-info-soft text-ink-800', warn: 'bg-warn-soft text-warn', danger: 'bg-danger-soft text-danger', ok: 'bg-ok-soft text-ok' }
  return <div className={cn('rounded-xl px-4 py-3 text-[14px]', tones[tone])}>{children}</div>
}

export function Modal({ open, onClose, title, children, footer }: { open: boolean; onClose: () => void; title: string; children: ReactNode; footer?: ReactNode }) {
  useEffect(() => {
    if (!open) return
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    const prev = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      window.removeEventListener('keydown', onKey)
      document.body.style.overflow = prev
    }
  }, [open, onClose])
  if (!open) return null
  return (
    <div className="fixed inset-0 z-[1000] flex items-end justify-center sm:items-center" role="dialog" aria-modal="true" aria-label={title}>
      <button aria-label="Close" className="absolute inset-0 bg-ink-950/50 backdrop-blur-[2px]" onClick={onClose} />
      <div className="relative max-h-[90vh] w-full overflow-y-auto rounded-t-3xl bg-card p-5 shadow-[var(--shadow-pop)] sm:max-w-lg sm:rounded-3xl">
        <div className="mb-4 flex items-center justify-between">
          <h2 className="text-lg font-semibold">{title}</h2>
          <button onClick={onClose} className="rounded-lg p-1.5 text-ink-500 hover:bg-ink-900/5" aria-label="Close dialog">
            <X className="size-5" />
          </button>
        </div>
        {children}
        {footer && <div className="mt-5 flex justify-end gap-2">{footer}</div>}
      </div>
    </div>
  )
}

export function Stars({ value, size = 14 }: { value?: number | null; size?: number }) {
  if (value == null) return <span className="text-[13px] text-ink-500">New</span>
  return (
    <span className="inline-flex items-center gap-1 text-[13px] font-semibold text-ink-800" aria-label={`Rated ${value} out of 5`}>
      <svg width={size} height={size} viewBox="0 0 20 20" aria-hidden className="text-ink-900">
        <path fill="currentColor" d="M10 1.5l2.6 5.4 5.9.8-4.3 4.1 1 5.8L10 14.8 4.8 17.6l1-5.8L1.5 7.7l5.9-.8z" />
      </svg>
      {value.toFixed(1)}
    </span>
  )
}

export function PageHeader({ title, subtitle, action, back }: { title: string; subtitle?: string; action?: ReactNode; back?: ReactNode }) {
  return (
    <div className="mb-5 flex items-end justify-between gap-3">
      <div>
        {back}
        <h1 className="text-[26px] font-semibold leading-tight sm:text-3xl">{title}</h1>
        {subtitle && <p className="mt-1 text-[15px] text-ink-500">{subtitle}</p>}
      </div>
      {action}
    </div>
  )
}
