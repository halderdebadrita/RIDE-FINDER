import { Client, type IMessage, type StompSubscription } from '@stomp/stompjs'
import { getAccessToken, refreshSession } from './api'

/**
 * One shared STOMP connection per tab. The access token is sent in the CONNECT frame (never in the URL);
 * the server re-checks ride membership on every SUBSCRIBE and SEND.
 */
type Handler = (body: unknown) => void
const subs = new Map<string, { handlers: Set<Handler>; sub?: StompSubscription }>()
let client: Client | null = null
const statusListeners = new Set<(connected: boolean) => void>()

function wsUrl() {
  const base = (import.meta.env.VITE_WS_URL as string | undefined) ?? `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws`
  return base
}

function ensureClient() {
  if (client) return client
  client = new Client({
    brokerURL: wsUrl(),
    reconnectDelay: 4000,
    heartbeatIncoming: 20000,
    heartbeatOutgoing: 20000,
    beforeConnect: async () => {
      if (!getAccessToken()) await refreshSession()
      client!.connectHeaders = { Authorization: `Bearer ${getAccessToken() ?? ''}` }
    },
    onConnect: () => {
      statusListeners.forEach((l) => l(true))
      for (const [dest, entry] of subs) entry.sub = subscribeRaw(dest)
    },
    onWebSocketClose: () => statusListeners.forEach((l) => l(false)),
    onStompError: async () => {
      // Usually an expired token: refresh and let the reconnect loop try again.
      await refreshSession()
    },
  })
  client.activate()
  return client
}

function subscribeRaw(dest: string) {
  return client!.subscribe(dest, (msg: IMessage) => {
    let body: unknown = msg.body
    try {
      body = JSON.parse(msg.body)
    } catch {
      /* plain text */
    }
    subs.get(dest)?.handlers.forEach((h) => h(body))
  })
}

export function subscribe(dest: string, handler: Handler) {
  const c = ensureClient()
  let entry = subs.get(dest)
  if (!entry) {
    entry = { handlers: new Set() }
    subs.set(dest, entry)
    if (c.connected) entry.sub = subscribeRaw(dest)
  }
  entry.handlers.add(handler)
  return () => {
    const e = subs.get(dest)
    if (!e) return
    e.handlers.delete(handler)
    if (e.handlers.size === 0) {
      e.sub?.unsubscribe()
      subs.delete(dest)
    }
  }
}

export function publish(dest: string, body: unknown) {
  const c = ensureClient()
  if (!c.connected) return false
  c.publish({ destination: dest, body: JSON.stringify(body) })
  return true
}

export function onConnection(listener: (connected: boolean) => void) {
  statusListeners.add(listener)
  listener(!!client?.connected)
  return () => statusListeners.delete(listener)
}

export function disconnectRealtime() {
  client?.deactivate()
  client = null
  subs.clear()
}
