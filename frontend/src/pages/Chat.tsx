import { useEffect, useLayoutEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { ChevronLeft, Lock, SendHorizontal, Wifi, WifiOff } from 'lucide-react'
import { api, errorMessage } from '@/lib/api'
import { useAuth } from '@/lib/auth'
import { formatDateTime, formatDay, formatTime } from '@/lib/format'
import { onConnection, publish, subscribe } from '@/lib/realtime'
import type { ChatMessage, RideDetail } from '@/lib/types'
import { Avatar, Button, ErrorState, Spinner, cn } from '@/components/ui'
import { useToast } from '@/components/Toast'

export default function Chat() {
  const { id } = useParams()
  const { user } = useAuth()
  const toast = useToast()
  const qc = useQueryClient()
  const ride = useQuery({ queryKey: ['ride', id], queryFn: () => api<RideDetail>(`/rides/${id}`) })
  const history = useQuery({
    queryKey: ['chat', id],
    queryFn: () => api<ChatMessage[]>(`/rides/${id}/messages?limit=100`),
    enabled: !!ride.data?.canChat,
    staleTime: Infinity,
  })
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [text, setText] = useState('')
  const [sending, setSending] = useState(false)
  const [connected, setConnected] = useState(false)
  const [loadingOlder, setLoadingOlder] = useState(false)
  const [hasOlder, setHasOlder] = useState(true)
  const listRef = useRef<HTMLDivElement>(null)
  const stickToBottom = useRef(true)

  useEffect(() => {
    if (history.data) {
      setMessages(history.data)
      setHasOlder(history.data.length >= 100)
    }
  }, [history.data])

  useEffect(() => {
    const off = onConnection(setConnected)
    return () => {
      off()
    }
  }, [])

  useEffect(() => {
    if (!ride.data?.canChat) return
    const off = subscribe(`/topic/rides/${id}`, (m) => {
      const msg = m as ChatMessage
      setMessages((prev) => (prev.some((p) => p.id === msg.id) ? prev : [...prev, msg]))
      if (msg.kind === 'SYSTEM') qc.invalidateQueries({ queryKey: ['ride', id] })
    })
    return () => {
      off()
    }
  }, [id, ride.data?.canChat, qc])

  useLayoutEffect(() => {
    const el = listRef.current
    if (el && stickToBottom.current) el.scrollTop = el.scrollHeight
  }, [messages])

  async function loadOlder() {
    if (!messages.length) return
    setLoadingOlder(true)
    const el = listRef.current
    const prevHeight = el?.scrollHeight ?? 0
    try {
      const older = await api<ChatMessage[]>(`/rides/${id}/messages?limit=50&before=${encodeURIComponent(messages[0].createdAt)}`)
      setHasOlder(older.length >= 50)
      stickToBottom.current = false
      setMessages((prev) => [...older.filter((o) => !prev.some((p) => p.id === o.id)), ...prev])
      requestAnimationFrame(() => {
        if (el) el.scrollTop = el.scrollHeight - prevHeight
      })
    } catch (err) {
      toast(errorMessage(err), 'error')
    } finally {
      setLoadingOlder(false)
    }
  }

  async function send(e: FormEvent) {
    e.preventDefault()
    const body = text.trim()
    if (!body) return
    stickToBottom.current = true
    setSending(true)
    try {
      // Prefer the socket; fall back to REST when disconnected. The server authorises both paths.
      if (!publish(`/app/rides/${id}/messages`, { body })) {
        const msg = await api<ChatMessage>(`/rides/${id}/messages`, { body: { body } })
        setMessages((prev) => (prev.some((p) => p.id === msg.id) ? prev : [...prev, msg]))
      }
      setText('')
    } catch (err) {
      toast(errorMessage(err), 'error')
    } finally {
      setSending(false)
    }
  }

  if (ride.isLoading) return <Spinner />
  if (ride.isError) return <ErrorState message={errorMessage(ride.error)} />
  const d = ride.data!
  if (!d.canChat)
    return (
      <div className="mx-auto max-w-lg">
        <div className="card flex flex-col items-center gap-3 p-8 text-center">
          <Lock className="size-6 text-ink-500" />
          <p className="font-semibold">This chat is only for the host and confirmed riders.</p>
          <Link to={`/rides/${id}`}><Button variant="secondary">Back to ride</Button></Link>
        </div>
      </div>
    )

  let lastDay = ''
  return (
    <div className="mx-auto flex h-[calc(100dvh-11rem)] max-w-3xl flex-col md:h-[calc(100dvh-8rem)]">
      <div className="flex items-center gap-3 border-b border-line pb-3">
        <Link to={`/rides/${id}`} className="rounded-lg p-1.5 text-ink-500 hover:bg-paper-2" aria-label="Back to ride"><ChevronLeft className="size-5" /></Link>
        <div className="min-w-0 flex-1">
          <h1 className="truncate text-[17px] font-semibold">{d.ride.origin.name} → {d.ride.destination.name}</h1>
          <p className="text-[13px] text-ink-500">{formatDateTime(d.ride.departureTime)} · {(d.participants?.length ?? 0) + 1} people</p>
        </div>
        <span className={cn('chip', connected ? 'bg-ok-soft text-ok' : 'bg-paper-2 text-ink-500')} title={connected ? 'Live' : 'Reconnecting; messages still send'}>
          {connected ? <Wifi className="size-3.5" /> : <WifiOff className="size-3.5" />}
          {connected ? 'Live' : 'Offline'}
        </span>
      </div>

      <div
        ref={listRef}
        className="flex-1 space-y-1 overflow-y-auto py-4"
        role="log"
        aria-live="polite"
        aria-label="Group chat messages"
        onScroll={(e) => {
          const el = e.currentTarget
          stickToBottom.current = el.scrollHeight - el.scrollTop - el.clientHeight < 80
        }}
      >
        {history.isLoading && <Spinner label="Loading messages" />}
        {hasOlder && messages.length > 0 && (
          <div className="pb-2 text-center">
            <Button size="sm" variant="ghost" loading={loadingOlder} onClick={loadOlder}>Load earlier messages</Button>
          </div>
        )}
        {!history.isLoading && messages.length === 0 && (
          <p className="py-10 text-center text-[14px] text-ink-500">Say hi and agree on a meeting point.</p>
        )}
        {messages.map((m, i) => {
          const day = formatDay(m.createdAt)
          const showDay = day !== lastDay
          lastDay = day
          const mine = m.sender?.id === user?.id
          const prev = messages[i - 1]
          const grouped = prev && prev.kind === 'TEXT' && prev.sender?.id === m.sender?.id && !showDay
          return (
            <div key={m.id}>
              {showDay && <p className="py-3 text-center text-[12px] font-medium text-ink-400">{day}</p>}
              {m.kind === 'SYSTEM' ? (
                <p className="mx-auto my-2 w-fit max-w-[90%] rounded-full bg-paper-2 px-3 py-1 text-center text-[12px] text-ink-600">{m.body}</p>
              ) : (
                <div className={cn('flex items-end gap-2', mine && 'flex-row-reverse', grouped ? 'mt-0.5' : 'mt-3')}>
                  <div className="w-7 shrink-0">{!mine && !grouped && m.sender && <Avatar name={m.sender.fullName} url={m.sender.avatarUrl} size={28} />}</div>
                  <div className={cn('max-w-[75%] rounded-2xl px-3.5 py-2', mine ? 'rounded-br-md bg-ink-900 text-paper' : 'rounded-bl-md border border-line bg-card')}>
                    {!mine && !grouped && <p className="mb-0.5 text-[12px] font-semibold text-ink-600">{m.sender?.fullName}</p>}
                    <p className="whitespace-pre-wrap break-words text-[15px]">{m.body}</p>
                    <p className={cn('mt-0.5 text-right text-[11px]', mine ? 'text-ink-400' : 'text-ink-400')}>{formatTime(m.createdAt)}</p>
                  </div>
                </div>
              )}
            </div>
          )
        })}
      </div>

      <form onSubmit={send} className="flex items-end gap-2 border-t border-line pt-3">
        <label htmlFor="chat-input" className="sr-only">Message</label>
        <textarea
          id="chat-input"
          rows={1}
          maxLength={1000}
          className="input max-h-32 min-h-11 resize-none"
          placeholder="Message the group"
          value={text}
          onChange={(e) => setText(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter' && !e.shiftKey) {
              e.preventDefault()
              send(e as unknown as FormEvent)
            }
          }}
        />
        <Button type="submit" aria-label="Send message" loading={sending} disabled={!text.trim()} className="h-11 w-11 shrink-0 px-0" icon={!sending ? <SendHorizontal className="size-5" /> : undefined} />
      </form>
    </div>
  )
}
