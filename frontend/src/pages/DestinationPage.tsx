import { useMemo, useState } from 'react'
import { useParams } from 'react-router-dom'
import PlaceCard from '../components/PlaceCard'
import SelectionTray from '../components/SelectionTray'
import { ErrorBox, Loading } from '../components/Status'
import { api } from '../lib/api'
import { useAsync, useDocumentTitle } from '../lib/hooks'
import { useSelection } from '../lib/selection'
import type { PlaceSummary } from '../lib/types'

export default function DestinationPage() {
  const { id = '' } = useParams()
  const dest = useAsync(() => api.destination(id), [id])
  const places = useAsync(() => api.places(id), [id])
  const sel = useSelection()
  const [circuit, setCircuit] = useState('')
  const [query, setQuery] = useState('')
  useDocumentTitle(dest.data?.name)

  const circuits = useMemo(() => [...new Set((places.data ?? []).map((p) => p.circuit))], [places.data])
  const groups = useMemo(() => {
    const q = query.trim().toLowerCase()
    const list = (places.data ?? []).filter((p) =>
      (!circuit || p.circuit === circuit) &&
      (!q || [p.name, p.area, p.circuit, ...p.tags].some((s) => s?.toLowerCase().includes(q))))
    const map = new Map<string, PlaceSummary[]>()
    list.forEach((p) => map.set(p.circuit, [...(map.get(p.circuit) ?? []), p]))
    return [...map.entries()]
  }, [places.data, circuit, query])

  if (dest.error) return <ErrorBox message={dest.error} onRetry={dest.reload} />
  if (dest.loading || !dest.data) return <Loading />
  const d = dest.data

  return (
    <>
      <section className="dest-hero" style={d.heroPhoto ? { backgroundImage: `url("${d.heroPhoto.url}")` } : undefined}>
        <div className="dest-hero-inner">
          <p className="eyebrow">{[d.country, d.state, d.district].filter(Boolean).join(' › ')}</p>
          <h1>{d.name}</h1>
          <p>{d.tagline}</p>
        </div>
      </section>
      <section className="info-row">
        <div className="panel"><h3>About</h3><p>{d.summary}</p></div>
        <div className="panel"><h3>Best time to visit</h3><p>{d.bestTime}</p></div>
      </section>

      <div className="filters">
        <input type="search" placeholder="Search places, areas or tags…" value={query}
          onChange={(e) => setQuery(e.target.value)} aria-label="Search places" />
        <div className="chips" role="group" aria-label="Filter by circuit">
          <button className={!circuit ? 'chip active' : 'chip'} onClick={() => setCircuit('')}>All areas</button>
          {circuits.map((c) => (
            <button key={c} className={circuit === c ? 'chip active' : 'chip'} onClick={() => setCircuit(c)}>{c}</button>
          ))}
        </div>
      </div>

      {places.loading && <Loading label="Loading places…" />}
      {places.error && <ErrorBox message={places.error} onRetry={places.reload} />}
      {!places.loading && groups.length === 0 && <p className="muted">No places match your search.</p>}
      {groups.map(([name, list]) => (
        <section key={name} className="circuit">
          <h2>{name} <span className="muted small">{list.length} {list.length === 1 ? 'place' : 'places'}</span></h2>
          <div className="place-grid">
            {list.map((p) => (
              <PlaceCard key={p.id} place={p} selected={sel.has(id, p.id)} onToggle={() => sel.toggle(id, p.id)} />
            ))}
          </div>
        </section>
      ))}
      <SelectionTray destinationId={id} />
    </>
  )
}
