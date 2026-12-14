import { Link } from 'react-router-dom'
import { ErrorBox, Loading } from '../components/Status'
import { api } from '../lib/api'
import { useAsync, useDocumentTitle } from '../lib/hooks'

export default function TripsPage() {
  useDocumentTitle('My trips')
  const { data, error, loading, reload } = useAsync(() => api.myItineraries(), [])
  return (
    <>
      <h1>My trips</h1>
      <p className="muted small">Trips are linked to this browser. Use a trip's share link to open it on another device.</p>
      {loading && <Loading />}
      {error && <ErrorBox message={error} onRetry={reload} />}
      {data && data.length === 0 && (
        <div className="panel empty-state">
          <p>No trips yet.</p>
          <Link className="btn primary" to="/">Explore destinations</Link>
        </div>
      )}
      <div className="trip-list">
        {data?.map((t) => (
          <Link key={t.id} to={`/trips/${t.id}`} className="panel trip-item">
            <b>{t.title}</b>
            <span className="muted small">
              {t.dayCount} {t.dayCount === 1 ? 'day' : 'days'} · {t.stopCount} stops
              {t.startDate && ` · from ${new Date(t.startDate + 'T00:00:00').toLocaleDateString()}`}
            </span>
          </Link>
        ))}
      </div>
    </>
  )
}
