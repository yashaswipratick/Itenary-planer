import Img from '../components/Img'
import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import DaysEditor from '../components/DaysEditor'
import { ErrorBox, Loading } from '../components/Status'
import TripForm from '../components/TripForm'
import { api } from '../lib/api'
import { useAsync, useDocumentTitle } from '../lib/hooks'
import { useSelection } from '../lib/selection'
import type { Day, ItineraryInput } from '../lib/types'

export default function PlannerPage() {
  const { destinationId = '' } = useParams()
  const navigate = useNavigate()
  const sel = useSelection()
  const dest = useAsync(() => api.destination(destinationId), [destinationId])
  const places = useAsync(() => api.places(destinationId), [destinationId])
  useDocumentTitle('Plan your trip')

  const picked = sel.selected(destinationId)
  const [dayCount, setDayCount] = useState(2)
  const [dayStart, setDayStart] = useState('09:00')
  const [dayEnd, setDayEnd] = useState('18:00')
  const [lunch, setLunch] = useState(true)
  const [trip, setTrip] = useState<ItineraryInput | null>(null)
  const [warnings, setWarnings] = useState<string[]>([])
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  if (dest.error) return <ErrorBox message={dest.error} onRetry={dest.reload} />
  if (dest.loading || places.loading || !dest.data) return <Loading />

  const byId = new Map((places.data ?? []).map((p) => [p.id, p]))
  const pickedPlaces = picked.map((id) => byId.get(id)).filter((p) => p !== undefined)

  const generate = async () => {
    setBusy(true)
    setError(null)
    try {
      const plan = await api.plan({ destinationId, placeIds: picked, dayCount, dayStart, dayEnd, includeLunch: lunch })
      setWarnings(plan.warnings)
      setTrip({
        title: trip?.title || `${dest.data!.name.split(' (')[0]} trip`,
        destinationId,
        startDate: trip?.startDate ?? null,
        travellers: trip?.travellers ?? 2,
        notes: trip?.notes ?? null,
        days: plan.days,
      })
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
    }
  }

  const save = async () => {
    if (!trip) return
    if (!trip.title.trim()) { setError('Give your trip a name.'); return }
    setBusy(true)
    setError(null)
    try {
      const saved = await api.createItinerary(trip)
      sel.clear(destinationId)
      navigate(`/trips/${saved.id}`)
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
    }
  }

  const reorder = (i: number, dir: -1 | 1) => {
    const ids = [...picked]
    const t = i + dir
    if (t < 0 || t >= ids.length) return
    ;[ids[i], ids[t]] = [ids[t], ids[i]]
    sel.set(destinationId, ids)
  }

  return (
    <div className="planner">
      <nav className="crumbs"><Link to={`/destinations/${destinationId}`}>← Back to {dest.data.name}</Link></nav>
      <h1>Plan your {dest.data.name.split(' (')[0]} trip</h1>

      <section className="panel">
        <h2>1 · Your places</h2>
        {pickedPlaces.length === 0
          ? <p>You haven't picked any places yet. <Link to={`/destinations/${destinationId}`}>Browse places</Link> and press <b>+ Add to trip</b>.</p>
          : (
            <ol className="picked">
              {pickedPlaces.map((p, i) => (
                <li key={p.id}>
                  {p.coverPhoto ? <Img src={p.coverPhoto.url} width={330} alt="" className="tiny" /> : <span className="placeholder tiny" aria-hidden>🏞</span>}
                  <div><b>{p.name}</b><span className="muted small">{p.circuit} · {p.duration}</span></div>
                  <div className="row-actions">
                    <button className="icon" onClick={() => reorder(i, -1)} disabled={i === 0} aria-label="Move up">↑</button>
                    <button className="icon" onClick={() => reorder(i, 1)} disabled={i === pickedPlaces.length - 1} aria-label="Move down">↓</button>
                    <button className="icon danger" onClick={() => sel.toggle(destinationId, p.id)} aria-label={`Remove ${p.name}`}>✕</button>
                  </div>
                </li>
              ))}
            </ol>
          )}
      </section>

      <section className="panel">
        <h2>2 · Trip shape</h2>
        <div className="form-grid">
          <label>Number of days
            <input type="number" min={1} max={14} value={dayCount} onChange={(e) => setDayCount(Math.min(14, Math.max(1, Number(e.target.value) || 1)))} />
          </label>
          <label>Day starts<input type="time" value={dayStart} onChange={(e) => setDayStart(e.target.value)} /></label>
          <label>Day ends<input type="time" value={dayEnd} onChange={(e) => setDayEnd(e.target.value)} /></label>
          <label className="check"><input type="checkbox" checked={lunch} onChange={(e) => setLunch(e.target.checked)} /> Include a lunch break</label>
        </div>
        <p className="muted small">Places in the same area are kept on the same day where possible. Times are estimates with a travel allowance between stops — adjust them as you like.</p>
        <button className="btn primary" disabled={busy || picked.length === 0} onClick={generate}>
          {trip ? 'Regenerate day-by-day plan' : 'Generate day-by-day plan'}
        </button>
      </section>

      {error && <ErrorBox message={error} />}

      {trip && (
        <section className="panel">
          <h2>3 · Review & save</h2>
          {warnings.length > 0 && <ul className="warnings">{warnings.map((w) => <li key={w}>{w}</li>)}</ul>}
          <TripForm value={trip} onChange={setTrip} />
          <DaysEditor days={trip.days} startDate={trip.startDate} places={places.data ?? []}
            onChange={(days: Day[]) => setTrip({ ...trip, days })} />
          <div className="save-bar">
            <button className="btn primary" disabled={busy} onClick={save}>{busy ? 'Saving…' : 'Save itinerary'}</button>
          </div>
        </section>
      )}
    </div>
  )
}
