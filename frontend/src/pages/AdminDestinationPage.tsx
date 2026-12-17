import { useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { AdminGate, Field } from '../components/AdminForm'
import { HistoryPanel } from '../components/AdminHistory'
import AdminPhotos from '../components/AdminPhotos'
import { photoItems } from '../lib/images'
import { slugify } from '../lib/slug'
import { ErrorBox, Loading } from '../components/Status'
import { adminApi, api, ApiError } from '../lib/api'
import { useAsync, useDocumentTitle } from '../lib/hooks'
import type { Destination, DestinationInput, Photo, PlaceSummary } from '../lib/types'

const EMPTY: DestinationInput = {
  id: '', name: '', country: 'India', state: '', district: '', tagline: '', summary: '', bestTime: '', historySourceUrl: '',
}

function toInput(d: Destination): DestinationInput {
  return {
    name: d.name ?? '', country: d.country ?? '', state: d.state ?? '', district: d.district ?? '', tagline: d.tagline ?? '',
    summary: d.summary ?? '', bestTime: d.bestTime ?? '', historySourceUrl: d.historySourceUrl ?? '',
    expectedUpdatedAt: d.updatedAt,
  }
}

export default function AdminDestinationPage() {
  return <AdminGate><DestinationEditor /></AdminGate>
}

function DestinationEditor() {
  const { id } = useParams()
  const isNew = !id
  const navigate = useNavigate()
  const notice = (useLocation().state as { notice?: string } | null)?.notice
  const loaded = useAsync(() => (id ? api.destination(id) : Promise.resolve(null)), [id])
  const [draft, setDraft] = useState<DestinationInput | null>(null)
  /** undefined = unchanged; null = removed */
  const [heroDraft, setHeroDraft] = useState<Photo | null | undefined>(undefined)
  const [idTouched, setIdTouched] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  useDocumentTitle(isNew ? 'New destination' : loaded.data ? `Edit ${loaded.data.name}` : 'Admin')

  if (loaded.error) return <ErrorBox message={loaded.error} onRetry={loaded.reload} />
  if (loaded.loading && !loaded.data) return <Loading /> // a reload keeps the page (and open panels) on screen
  const value = draft ?? (loaded.data ? toInput(loaded.data) : EMPTY)
  const set = (patch: Partial<DestinationInput>) => setDraft({ ...value, ...patch })

  const save = async (e: React.FormEvent) => {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      let saved = isNew ? await adminApi.createDestination(value)
        : draft ? await adminApi.updateDestination(id, value) : loaded.data!
      if (heroDraft !== undefined) {
        saved = await adminApi.setHeroPhoto(saved.id, heroDraft && photoItems([heroDraft])[0], saved.updatedAt)
      }
      setDraft(null)
      setHeroDraft(undefined)
      if (isNew) navigate(`/admin/destinations/${saved.id}`, { state: { notice: 'Destination created.' } })
      else { loaded.reload(); navigate('.', { replace: true, state: { notice: 'Saved.' } }) }
    } catch (err) {
      setError(err instanceof ApiError && err.status === 409 && !isNew
        ? `${err.message}` : err instanceof Error ? err.message : 'Save failed')
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <p className="crumbs"><Link to="/admin">Admin</Link> › {isNew ? 'New destination' : loaded.data?.name}</p>
      <form className="panel admin" onSubmit={save}>
        <h1>{isNew ? 'New destination' : `Edit ${loaded.data?.name}`}</h1>
        {notice && !draft && heroDraft === undefined && <p className="notice" role="status">{notice}</p>}
        <div className="form-grid">
          <Field label="Name" required max={120} value={value.name}
            onChange={(name) => set({ name, ...(isNew && !idTouched ? { id: slugify(name) } : {}) })} />
          {isNew && (
            <Field label="Id (in the address)" required max={80} value={value.id ?? ''}
              hint="Lower-case words and hyphens. Cannot be changed later."
              onChange={(v) => { setIdTouched(true); set({ id: v }) }} />
          )}
          <Field label="Country" required max={80} value={value.country} onChange={(country) => set({ country })} />
          <Field label="State / region" max={80} value={value.state} onChange={(state) => set({ state })} />
          <Field label="District" max={120} value={value.district ?? ''} onChange={(district) => set({ district })} />
          <Field label="Tagline" wide max={200} value={value.tagline} onChange={(tagline) => set({ tagline })} />
          <Field label="About" rows={4} max={4000} value={value.summary} onChange={(summary) => set({ summary })} />
          <Field label="Best time to visit" rows={2} max={1000} value={value.bestTime} onChange={(bestTime) => set({ bestTime })} />
          <Field label="History source (URL)" type="url" wide max={500} value={value.historySourceUrl}
            onChange={(historySourceUrl) => set({ historySourceUrl })} />
        </div>
        <AdminPhotos max={1} onChange={(list) => setHeroDraft(list[0] ?? null)}
          suggest={isNew || !id ? undefined : () => adminApi.destinationPhotoSuggestions(id)}
          photos={(heroDraft === undefined ? loaded.data?.heroPhoto : heroDraft) ? [(heroDraft === undefined ? loaded.data?.heroPhoto : heroDraft)!] : []} />
        {error && <ErrorBox message={error} onRetry={error.includes('changed by someone else') ? () => { setDraft(null); setHeroDraft(undefined); setError(null); loaded.reload() } : undefined} />}
        <div className="row-actions">
          <button className="btn primary" disabled={busy}>{busy ? 'Saving…' : isNew ? 'Create destination' : 'Save changes'}</button>
          {(draft || heroDraft !== undefined) && !isNew && <button type="button" className="btn ghost" onClick={() => { setDraft(null); setHeroDraft(undefined) }}>Discard changes</button>}
          {!isNew && <Link className="btn ghost" to={`/destinations/${id}`}>View on site ↗</Link>}
        </div>
      </form>
      {!isNew && id && <PlacesTable destinationId={id} />}
      {!isNew && id && <HistoryPanel load={(limit) => adminApi.destinationChanges(id, limit)} version={loaded.data?.updatedAt} />}
    </>
  )
}

function PlacesTable({ destinationId }: { destinationId: string }) {
  const places = useAsync(() => adminApi.places(destinationId), [destinationId])
  const [busyId, setBusyId] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  const toggle = async (card: PlaceSummary) => {
    setBusyId(card.id)
    setError(null)
    try {
      const place = await adminApi.place(card.id) // the current version, for the "changed since" check
      await adminApi.setHidden(card.id, !card.hidden, place.updatedAt)
      places.reload()
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not change visibility')
    } finally {
      setBusyId(null)
    }
  }

  return (
    <section className="panel admin">
      <div className="admin-head">
        <h2>Places</h2>
        <Link className="btn primary small" to={`/admin/places/new?destination=${encodeURIComponent(destinationId)}`}>+ New place</Link>
      </div>
      {error && <ErrorBox message={error} />}
      {places.error && <ErrorBox message={places.error} onRetry={places.reload} />}
      {places.loading && !places.data && <Loading />}
      {places.data && places.data.length === 0 && <p className="muted">No places yet.</p>}
      {places.data && places.data.length > 0 && (
        <div className="admin-table-wrap">
          <table className="admin-table">
            <thead><tr><th>Place</th><th>Circuit</th><th>Photos</th><th>Status</th><th aria-label="Actions" /></tr></thead>
            <tbody>
              {places.data.map((p) => (
                <tr key={p.id} className={p.hidden ? 'is-hidden' : undefined}>
                  <td><b>{p.name}</b><div className="muted small">{p.id}</div></td>
                  <td>{p.circuit}</td>
                  <td>{p.photoCount ?? 0}</td>
                  <td>{p.hidden ? <span className="badge muted-badge">Hidden</span> : <span className="badge">Visible</span>}</td>
                  <td>
                    <div className="row-actions">
                      <Link className="btn small" to={`/admin/places/${p.id}`}>Edit</Link>
                      <button className="btn small ghost" disabled={busyId === p.id} onClick={() => void toggle(p)}>
                        {busyId === p.id ? '…' : p.hidden ? 'Show' : 'Hide'}
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
