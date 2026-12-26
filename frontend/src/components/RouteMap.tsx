import { useEffect } from 'react'
import { CircleMarker, MapContainer, Polyline, TileLayer, Tooltip, useMap } from 'react-leaflet'
import type { LatLngBoundsExpression, LatLngExpression } from 'leaflet'
import type { LatLng } from '@/lib/types'

export interface MapPoint {
  at: LatLng
  label: string
  kind: 'start' | 'end' | 'pickup' | 'drop' | 'meet'
}

export interface MapLine {
  points: [number, number][]
  kind: 'host' | 'rider' | 'shared'
}

const SRM: LatLngExpression = [12.8231, 80.0444]

const lineStyle = {
  host: { color: '#0B1222', weight: 5, opacity: 0.9 },
  rider: { color: '#59647D', weight: 3, opacity: 0.85, dashArray: '6 8' },
  shared: { color: '#8AC10F', weight: 7, opacity: 0.9 },
}

const pointStyle = {
  start: { color: '#0B1222', fillColor: '#F6F3EC', radius: 7 },
  end: { color: '#0B1222', fillColor: '#0B1222', radius: 7 },
  pickup: { color: '#0B1222', fillColor: '#C8F25C', radius: 7 },
  drop: { color: '#0B1222', fillColor: '#C8F25C', radius: 7 },
  meet: { color: '#4E6B06', fillColor: '#ffffff', radius: 5 },
}

function FitBounds({ bounds }: { bounds: [number, number][] }) {
  const map = useMap()
  const key = bounds.length ? `${bounds[0]}-${bounds[bounds.length - 1]}-${bounds.length}` : ''
  useEffect(() => {
    if (bounds.length >= 2) map.fitBounds(bounds as LatLngBoundsExpression, { padding: [28, 28] })
    else if (bounds.length === 1) map.setView(bounds[0] as LatLngExpression, 14)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, map])
  return null
}

/** OpenStreetMap map showing routes and labelled points. Purely presentational; no live location. */
export function RouteMap({ lines = [], points = [], className = 'h-64', interactive = true }: { lines?: MapLine[]; points?: MapPoint[]; className?: string; interactive?: boolean }) {
  const all: [number, number][] = [...lines.flatMap((l) => l.points), ...points.map((p) => [p.at.lat, p.at.lng] as [number, number])]
  return (
    <div className={`relative isolate overflow-hidden rounded-2xl border border-line ${className}`}>
      <MapContainer
        center={SRM}
        zoom={12}
        scrollWheelZoom={false}
        dragging={interactive}
        zoomControl={interactive}
        attributionControl
        className="h-full w-full"
      >
        <TileLayer
          url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
          maxZoom={19}
        />
        {lines.map((l, i) => (
          <Polyline key={i} positions={l.points} pathOptions={lineStyle[l.kind]} />
        ))}
        {points.map((p, i) => (
          <CircleMarker key={i} center={[p.at.lat, p.at.lng]} pathOptions={{ ...pointStyle[p.kind], weight: 2.5, fillOpacity: 1 }} radius={pointStyle[p.kind].radius}>
            <Tooltip direction="top" offset={[0, -6]}>{p.label}</Tooltip>
          </CircleMarker>
        ))}
        <FitBounds bounds={all} />
      </MapContainer>
    </div>
  )
}
