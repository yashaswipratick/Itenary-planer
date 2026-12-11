import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import DaysEditor from '../components/DaysEditor'
import { ErrorBox, Loading } from '../components/Status'
import TripForm from '../components/TripForm'
import { api } from '../lib/api'
import { useAsync, useDocumentTitle } from '../lib/hooks'
import type { ItineraryInput } from '../lib/types'

export default function EditTripPage() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const it = useAsync(() => api.itinerary(id), [id])
  const destId = it.data?.destinationId
  const places = useAsync(() => (destId ? api.places(destId) : Promise.resolve([])), [destId])
  const [draft, setTrip] = useState<ItineraryInput | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  useDocumentTitle(it.data ? `Edit ${it.data.title}` : undefined)

  // until the user edits something, the draft is the saved itinerary
  const trip: ItineraryInput | null = draft ?? (it.data && {
    title: it.data.title, destinationId: it.data.destinationId, startDate: it.data.startDate,
    travellers: it.data.travellers, notes: it.data.notes, days: it.data.days,
  })

  if (it.error) return <ErrorBox message={it.error} onRetry={it.reload} />
  if (it.loading || !trip) return <Loading />
  if (!it.data?.editable) {
    return <ErrorBox message="Only the browser that created this itinerary can edit it." />
  }

  const save = async () => {
    if (!trip.title.trim()) { setError('Give your trip a name.'); return }
    setBusy(true)
    setError(null)
    try {
      await api.updateItinerary(id, trip)
      navigate(`/trips/${id}`)
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
    }
  }

  return (
    <div className="planner">
      <nav className="crumbs"><Link to={`/trips/${id}`}>← Back to itinerary</Link></nav>
      <h1>Edit itinerary</h1>
      <section className="panel">
        <TripForm value={trip} onChange={setTrip} />
        <DaysEditor days={trip.days} startDate={trip.startDate} places={places.data ?? []}
          onChange={(days) => setTrip({ ...trip, days })} />
        {error && <ErrorBox message={error} />}
        <div className="save-bar">
          <Link className="btn" to={`/trips/${id}`}>Cancel</Link>
          <button className="btn primary" disabled={busy} onClick={save}>{busy ? 'Saving…' : 'Save changes'}</button>
        </div>
      </section>
    </div>
  )
}
