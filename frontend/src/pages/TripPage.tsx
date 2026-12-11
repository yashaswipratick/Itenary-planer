import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { ErrorBox, Loading } from '../components/Status'
import { api, mapsRouteUrl, mapsSearchUrl } from '../lib/api'
import { useAsync, useDocumentTitle } from '../lib/hooks'
import { addMinutes, dayDate, formatDuration } from '../lib/time'
import type { Itinerary } from '../lib/types'

export default function TripPage() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const { data, error, loading, reload } = useAsync(() => api.itinerary(id), [id])
  const [trip, setTrip] = useState<Itinerary | null>(null)
  const [msg, setMsg] = useState<string | null>(null)
  const it = trip ?? data
  useDocumentTitle(it?.title)

  if (error) return <ErrorBox message={error} onRetry={reload} />
  if (loading || !it) return <Loading />

  const toggleVisited = async (d: number, s: number) => {
    const days = it.days.map((day, i) => i !== d ? day : {
      ...day, stops: day.stops.map((st, j) => j !== s ? st : { ...st, visited: !st.visited }),
    })
    const prev = it
    setTrip({ ...it, days })
    try {
      const { title, destinationId, startDate, travellers, notes } = it
      setTrip(await api.updateItinerary(it.id, { title, destinationId, startDate, travellers, notes, days }))
    } catch (e) {
      setTrip(prev)
      setMsg((e as Error).message)
    }
  }

  const share = async () => {
    const url = window.location.href
    try {
      await navigator.clipboard.writeText(url)
      setMsg('Share link copied. Anyone with the link can view (not edit) this trip.')
    } catch {
      setMsg(`Share this link: ${url}`)
    }
  }

  const remove = async () => {
    if (!confirm(`Delete "${it.title}"? This cannot be undone.`)) return
    try {
      await api.deleteItinerary(it.id)
      navigate('/trips')
    } catch (e) {
      setMsg((e as Error).message)
    }
  }

  const total = it.days.reduce((n, d) => n + d.stops.length, 0)
  const visited = it.days.reduce((n, d) => n + d.stops.filter((s) => s.visited).length, 0)

  return (
    <div className="trip">
      <header className="place-head">
        <div>
          <h1>{it.title}</h1>
          <p className="muted">
            {it.days.length} {it.days.length === 1 ? 'day' : 'days'}
            {it.startDate && ` · starts ${new Date(it.startDate + 'T00:00:00').toLocaleDateString(undefined, { dateStyle: 'medium' })}`}
            {it.travellers && ` · ${it.travellers} ${it.travellers === 1 ? 'traveller' : 'travellers'}`}
            {total > 0 && ` · ${visited}/${total} visited`}
          </p>
        </div>
        <div className="head-actions">
          <button className="btn" onClick={share}>Share</button>
          {it.editable && <Link className="btn" to={`/trips/${it.id}/edit`}>Edit</Link>}
          {it.editable && <button className="btn danger" onClick={remove}>Delete</button>}
        </div>
      </header>
      {msg && <p className="notice" role="status">{msg}</p>}
      {it.notes && <p className="panel">{it.notes}</p>}

      {it.days.map((day, d) => {
        const route = mapsRouteUrl(day.stops.filter((s) => s.placeId || s.mapQuery).map((s) => s.mapQuery || s.name))
        return (
          <section key={d} className="panel day-view">
            <header className="day-head">
              <div>
                <h2>Day {day.dayNumber}{dayDate(it.startDate, day.dayNumber) && <span className="muted small"> · {dayDate(it.startDate, day.dayNumber)}</span>}</h2>
                {day.title && <p className="muted">{day.title}</p>}
              </div>
              {route && <a className="btn small" href={route} target="_blank" rel="noreferrer">Day route in Maps ↗</a>}
            </header>
            {day.stops.length === 0 && <p className="muted">Free day.</p>}
            <ol className="timeline">
              {day.stops.map((s, k) => (
                <li key={k} className={(s.visited ? 'visited ' : '') + (s.placeId ? '' : 'custom')}>
                  <span className="time">{s.startTime ?? '—'}{s.startTime && s.durationMinutes ? `–${addMinutes(s.startTime, s.durationMinutes) ?? ''}` : ''}</span>
                  <div className="what">
                    {s.placeId ? <Link to={`/places/${s.placeId}`}><b>{s.name}</b></Link> : <b>{s.name}</b>}
                    <span className="muted small">{formatDuration(s.durationMinutes)}</span>
                    {s.notes && <p className="small">{s.notes}</p>}
                  </div>
                  <div className="row-actions">
                    {(s.mapQuery || s.placeId) && <a className="icon" href={mapsSearchUrl(s.mapQuery || s.name)} target="_blank" rel="noreferrer" aria-label={`Open ${s.name} in Maps`}>⌖</a>}
                    {it.editable && (
                      <label className="check small">
                        <input type="checkbox" checked={s.visited} onChange={() => toggleVisited(d, k)} /> Visited
                      </label>
                    )}
                  </div>
                </li>
              ))}
            </ol>
          </section>
        )
      })}
    </div>
  )
}
