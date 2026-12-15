import { Link, useParams } from 'react-router-dom'
import MapsPhotoLink from '../components/MapsPhotoLink'
import PhotoGallery from '../components/PhotoGallery'
import SelectionTray from '../components/SelectionTray'
import { ErrorBox, Loading } from '../components/Status'
import { api, mapsSearchUrl } from '../lib/api'
import { useAsync, useDocumentTitle } from '../lib/hooks'
import { useSelection } from '../lib/selection'

/** "Wikipedia — Abbey Falls (CC BY-SA 4.0)" for Wikipedia articles; otherwise the site's name. */
function sourceLabel(url: string): string {
  try {
    const u = new URL(url)
    const article = u.pathname.split('/wiki/')[1]
    if (u.hostname.endsWith('wikipedia.org') && article) {
      return `Wikipedia — ${decodeURIComponent(article).replace(/_/g, ' ')} (CC BY-SA 4.0)`
    }
    return u.hostname.replace(/^www\./, '')
  } catch {
    return url
  }
}

export default function PlacePage() {
  const { id = '' } = useParams()
  const { data, error, loading, reload } = useAsync(() => api.place(id), [id])
  const sel = useSelection()
  useDocumentTitle(data?.place.name)

  if (error) return <ErrorBox message={error} onRetry={reload} />
  if (loading || !data) return <Loading />
  const p = data.place
  const picked = sel.has(p.destinationId, p.id)

  return (
    <article className="place-page">
      <nav className="crumbs">
        <Link to={`/destinations/${p.destinationId}`}>← Back to all places</Link>
      </nav>
      <header className="place-head">
        <div>
          <div className="tags">{p.tags.map((t) => <span key={t} className="tag">{t}</span>)}</div>
          <h1>{p.name}</h1>
          <p className="muted">{[p.area, p.circuit].filter(Boolean).join(' · ')}</p>
        </div>
        <div className="head-actions">
          <a className="btn" href={mapsSearchUrl(p.mapQuery || p.name)} target="_blank" rel="noreferrer">Open in Maps</a>
          <button className={picked ? 'btn primary' : 'btn'} onClick={() => sel.toggle(p.destinationId, p.id)} aria-pressed={picked}>
            {picked ? '✓ In your trip' : '+ Add to trip'}
          </button>
        </div>
      </header>

      <div className="place-layout">
        <div>
          {/* sections without content are left out rather than shown empty */}
          {p.photos.length > 0
            ? <PhotoGallery photos={p.photos} name={p.name} />
            : <MapsPhotoLink query={p.mapQuery || p.name} name={p.name} big className="place-maps-photo" />}
          <section className="prose">
            {p.overview && <><h2>Overview</h2><p>{p.overview}</p></>}
            {p.whyFamous && <><h2>Why it's famous</h2><p>{p.whyFamous}</p></>}
            {p.history && (
              <>
                <h2>History & background</h2>
                {p.history.split(/\n\n+/).map((para, i) => <p key={i}>{para}</p>)}
                {p.historySourceUrl && (
                  <p className="source">
                    Source: <a href={p.historySourceUrl} target="_blank" rel="noreferrer">{sourceLabel(p.historySourceUrl)}</a>
                  </p>
                )}
              </>
            )}
          </section>
        </div>
        <aside className="facts">
          {p.bestTime && <div className="panel"><h3>Best time to visit</h3><p>{p.bestTime}</p></div>}
          {(p.duration || p.crowd) && (
            <div className="panel">
              <h3>Plan your visit</h3>
              <dl>
                {p.duration && <><dt>Time needed</dt><dd>{p.duration}</dd></>}
                {p.crowd && <><dt>Crowds</dt><dd>{p.crowd}</dd></>}
              </dl>
            </div>
          )}
          {(p.notes || p.officialUrl) && (
            <div className="panel"><h3>Practical notes</h3>{p.notes && <p>{p.notes}</p>}
              {p.officialUrl && <p><a href={p.officialUrl} target="_blank" rel="noreferrer">Official information ↗</a></p>}
            </div>
          )}
          {data.nearby.length > 0 && (
            <div className="panel">
              <h3>Pairs well with</h3>
              <ul className="links">
                {data.nearby.map((n) => <li key={n.id}><Link to={`/places/${n.id}`}>{n.name}</Link></li>)}
              </ul>
            </div>
          )}
        </aside>
      </div>
      <SelectionTray destinationId={p.destinationId} />
    </article>
  )
}
