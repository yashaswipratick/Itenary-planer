import { useMemo } from 'react'
import Img from '../components/Img'
import { Link } from 'react-router-dom'
import { PhotoCredit } from '../components/PhotoGallery'
import { ErrorBox, Loading } from '../components/Status'
import { api } from '../lib/api'
import { useAsync, useDocumentTitle } from '../lib/hooks'
import type { Destination } from '../lib/types'

interface StateGroup { key: string; name: string; country: string; count: number; districts: { name: string; items: Destination[] }[] }

/** country > state > district > destinations; destinations with no district sit under "Other places". */
function group(list: Destination[]): StateGroup[] {
  const byState = new Map<string, StateGroup>()
  for (const d of list) {
    const name = d.state || 'Other regions'
    const key = `${d.country}-${name}`.toLowerCase().replace(/[^a-z0-9]+/g, '-')
    const st = byState.get(key) ?? { key, name, country: d.country, count: 0, districts: [] }
    byState.set(key, st)
    const dn = d.district || 'Other places'
    let di = st.districts.find((x) => x.name === dn)
    if (!di) { di = { name: dn, items: [] }; st.districts.push(di) }
    di.items.push(d)
    st.count++
  }
  const other = 'Other places'
  for (const st of byState.values()) {
    st.districts.sort((a, b) => (a.name === other ? 1 : b.name === other ? -1 : a.name.localeCompare(b.name)))
  }
  return [...byState.values()].sort((a, b) => a.name.localeCompare(b.name))
}

export default function HomePage() {
  useDocumentTitle('Destinations')
  const { data, error, loading, reload } = useAsync(() => api.destinations(), [])
  const states = useMemo(() => group(data ?? []), [data])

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
      {states.length > 1 && (
        <nav className="state-jump" aria-label="Jump to a state">
          {states.map((st) => <a key={st.key} href={`#${st.key}`}>{st.name} <span className="muted">({st.count})</span></a>)}
        </nav>
      )}
      {states.map((st) => (
        <section key={st.key} id={st.key} className="state-section">
          <h2 className="state-title">{st.name} <span className="muted">· {st.country}</span></h2>
          {st.districts.map((di) => (
            <div key={di.name} className="district-block">
              <h3 className="district-title">{di.name} <span className="muted">({di.items.length})</span></h3>
              <div className="dest-grid">
                {di.items.map((d) => (
                  <article key={d.id} className="dest-card">
                    <Link to={`/destinations/${d.id}`} className="dest-photo">
                      {d.heroPhoto ? <Img src={d.heroPhoto.url} alt={d.heroPhoto.caption || d.name} /> : <div className="placeholder" aria-hidden>🏞</div>}
                    </Link>
                    <div className="card-body">
                      <p className="eyebrow">{[d.district, d.state, d.country].filter(Boolean).join(', ')}</p>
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
            </div>
          ))}
        </section>
      ))}
    </>
  )
}
