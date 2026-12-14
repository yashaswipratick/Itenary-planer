import Img from '../components/Img'
import { Link } from 'react-router-dom'
import { PhotoCredit } from '../components/PhotoGallery'
import { ErrorBox, Loading } from '../components/Status'
import { api } from '../lib/api'
import { useAsync, useDocumentTitle } from '../lib/hooks'

export default function HomePage() {
  useDocumentTitle('Destinations')
  const { data, error, loading, reload } = useAsync(() => api.destinations(), [])

  return (
    <>
      <section className="intro">
        <h1>Where do you want to roam?</h1>
        <p className="lead">
          Browse places with photos, history, why they're famous and the best time to go. Pick the ones you like
          and RoamPlan turns them into a day-by-day itinerary.
        </p>
      </section>
      {loading && <Loading />}
      {error && <ErrorBox message={error} onRetry={reload} />}
      <div className="dest-grid">
        {data?.map((d) => (
          <article key={d.id} className="dest-card">
            <Link to={`/destinations/${d.id}`} className="dest-photo">
              {d.heroPhoto ? <Img src={d.heroPhoto.url} alt={d.heroPhoto.caption || d.name} /> : <div className="placeholder" aria-hidden>🏞</div>}
            </Link>
            <div className="card-body">
              <p className="eyebrow">{d.state}, {d.country}</p>
              <h2><Link to={`/destinations/${d.id}`}>{d.name}</Link></h2>
              <p className="muted">{d.tagline}</p>
              <p className="small"><b>Best time:</b> {d.bestTime}</p>
              <div className="card-actions">
                <Link className="btn primary" to={`/destinations/${d.id}`}>Explore places →</Link>
              </div>
              {d.heroPhoto && <PhotoCredit photo={d.heroPhoto} />}
            </div>
          </article>
        ))}
      </div>
    </>
  )
}
