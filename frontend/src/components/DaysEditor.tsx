import { useState } from 'react'
import { Link } from 'react-router-dom'
import { addMinutes, dayDate } from '../lib/time'
import type { Day, PlaceSummary, Stop } from '../lib/types'

interface Props {
  days: Day[]
  startDate: string | null
  places: PlaceSummary[]
  onChange: (days: Day[]) => void
}

const TRAVEL_GAP = 30

/** Re-sequence a day's times from its first stop, with a travel allowance between real places. */
function retime(stops: Stop[]): Stop[] {
  let clock = stops[0]?.startTime ?? '09:00'
  return stops.map((s, i) => {
    if (i > 0) {
      const prev = stops[i - 1]
      const gap = s.placeId && prev.placeId ? TRAVEL_GAP : 0
      clock = addMinutes(clock, (prev.durationMinutes ?? 60) + gap) ?? clock
    }
    return { ...s, startTime: clock }
  })
}

export default function DaysEditor({ days, startDate, places, onChange }: Props) {
  const [addTo, setAddTo] = useState<Record<number, string>>({})
  const usedIds = new Set(days.flatMap((d) => d.stops.map((s) => s.placeId)).filter(Boolean))
  const unused = places.filter((p) => !usedIds.has(p.id))

  const setDay = (i: number, day: Day) => onChange(days.map((d, j) => (j === i ? day : d)))
  const setStops = (i: number, stops: Stop[]) => setDay(i, { ...days[i], stops })
  const updateStop = (i: number, k: number, patch: Partial<Stop>) =>
    setStops(i, days[i].stops.map((s, j) => (j === k ? { ...s, ...patch } : s)))

  const move = (i: number, k: number, dir: -1 | 1) => {
    const stops = [...days[i].stops]
    const t = k + dir
    if (t < 0 || t >= stops.length) return
    ;[stops[k], stops[t]] = [stops[t], stops[k]]
    setStops(i, stops)
  }
  const moveToDay = (i: number, k: number, target: number) => {
    const stop = days[i].stops[k]
    onChange(days.map((d, j) => {
      if (j === i) return { ...d, stops: d.stops.filter((_, x) => x !== k) }
      if (j === target) {
        const last = d.stops.at(-1)
        const start = last ? addMinutes(last.startTime, (last.durationMinutes ?? 60) + TRAVEL_GAP) : '09:00'
        return { ...d, stops: [...d.stops, { ...stop, startTime: start }] }
      }
      return d
    }))
  }
  const addPlace = (i: number) => {
    const p = places.find((x) => x.id === addTo[i])
    if (!p) return
    const last = days[i].stops.at(-1)
    const start = last ? addMinutes(last.startTime, (last.durationMinutes ?? 60) + TRAVEL_GAP) : '09:00'
    setStops(i, [...days[i].stops, { placeId: p.id, name: p.name, startTime: start, durationMinutes: 90, notes: null, mapQuery: p.name, visited: false }])
    setAddTo({ ...addTo, [i]: '' })
  }
  const addCustom = (i: number) => {
    const last = days[i].stops.at(-1)
    const start = last ? addMinutes(last.startTime, last.durationMinutes ?? 60) : '09:00'
    setStops(i, [...days[i].stops, { placeId: null, name: 'New stop', startTime: start, durationMinutes: 60, notes: null, mapQuery: null, visited: false }])
  }
  const addDay = () => onChange([...days, { dayNumber: days.length + 1, title: '', stops: [] }])
  const removeDay = (i: number) => {
    if (days[i].stops.length && !confirm(`Remove day ${i + 1} and its ${days[i].stops.length} stops?`)) return
    onChange(days.filter((_, j) => j !== i).map((d, j) => ({ ...d, dayNumber: j + 1 })))
  }

  return (
    <div className="days">
      {days.map((day, i) => (
        <section key={i} className="day panel">
          <header className="day-head">
            <div>
              <h3>Day {i + 1}{dayDate(startDate, i + 1) && <span className="muted small"> · {dayDate(startDate, i + 1)}</span>}</h3>
              <input className="day-title" value={day.title ?? ''} placeholder="Day title (optional)" maxLength={120}
                onChange={(e) => setDay(i, { ...day, title: e.target.value })} aria-label={`Day ${i + 1} title`} />
            </div>
            <div className="row-actions">
              {day.stops.length > 1 && <button className="btn small" onClick={() => setStops(i, retime(day.stops))} title="Recalculate times in the current order">Re-time</button>}
              {days.length > 1 && <button className="btn small danger" onClick={() => removeDay(i)}>Remove day</button>}
            </div>
          </header>
          {day.stops.length === 0 && <p className="muted small">No stops yet — a free day, or add places below.</p>}
          <ol className="stops">
            {day.stops.map((s, k) => (
              <li key={k} className={'stop' + (s.placeId ? '' : ' custom')}>
                <input type="time" value={s.startTime ?? ''} aria-label="Start time"
                  onChange={(e) => updateStop(i, k, { startTime: e.target.value || null })} />
                <div className="stop-main">
                  {s.placeId
                    ? <Link to={`/places/${s.placeId}`} target="_blank" className="stop-name">{s.name}</Link>
                    : <input className="stop-name-input" value={s.name} maxLength={160} aria-label="Stop name"
                        onChange={(e) => updateStop(i, k, { name: e.target.value })} />}
                  <input className="stop-notes" value={s.notes ?? ''} placeholder="Notes" maxLength={2000} aria-label="Notes"
                    onChange={(e) => updateStop(i, k, { notes: e.target.value || null })} />
                </div>
                <label className="dur">
                  <input type="number" min={0} max={1440} step={15} value={s.durationMinutes ?? ''} aria-label="Duration in minutes"
                    onChange={(e) => updateStop(i, k, { durationMinutes: e.target.value === '' ? null : Number(e.target.value) })} />
                  <span className="muted small">min</span>
                </label>
                <div className="row-actions">
                  <button className="icon" onClick={() => move(i, k, -1)} disabled={k === 0} aria-label="Move up">↑</button>
                  <button className="icon" onClick={() => move(i, k, 1)} disabled={k === day.stops.length - 1} aria-label="Move down">↓</button>
                  {days.length > 1 && (
                    <select value="" aria-label="Move to another day" onChange={(e) => moveToDay(i, k, Number(e.target.value))}>
                      <option value="" disabled>Move…</option>
                      {days.map((_, j) => j !== i && <option key={j} value={j}>Day {j + 1}</option>)}
                    </select>
                  )}
                  <button className="icon danger" onClick={() => setStops(i, day.stops.filter((_, x) => x !== k))} aria-label="Remove stop">✕</button>
                </div>
              </li>
            ))}
          </ol>
          <div className="day-add">
            {unused.length > 0 && (
              <>
                <select value={addTo[i] ?? ''} onChange={(e) => setAddTo({ ...addTo, [i]: e.target.value })} aria-label="Place to add">
                  <option value="">Add a place…</option>
                  {unused.map((p) => <option key={p.id} value={p.id}>{p.name} ({p.circuit})</option>)}
                </select>
                <button className="btn small" disabled={!addTo[i]} onClick={() => addPlace(i)}>Add</button>
              </>
            )}
            <button className="btn small ghost" onClick={() => addCustom(i)}>+ Custom stop</button>
          </div>
        </section>
      ))}
      {days.length < 14 && <button className="btn" onClick={addDay}>+ Add a day</button>}
    </div>
  )
}
