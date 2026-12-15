import { useState } from 'react'
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { HistoryPanel } from '../components/AdminHistory'
import AdminPhotos from '../components/AdminPhotos'
import { photoItems } from '../lib/images'
import { AdminGate, Field } from '../components/AdminForm'
import { slugify } from '../lib/slug'
import { ErrorBox, Loading } from '../components/Status'
import { adminApi, api } from '../lib/api'
import { useAsync, useDocumentTitle } from '../lib/hooks'
import type { Photo, Place, PlaceInput } from '../lib/types'

const EMPTY: PlaceInput = {
  id: '', name: '', area: '', circuit: '', tags: [], crowd: '', duration: '', overview: '', whyFamous: '',
  bestTime: '', history: '', historySourceUrl: '', notes: '', mapQuery: '', officialUrl: '', nearby: [], hidden: false,
}

function toInput(p: Place): PlaceInput {
  return {
    name: p.name ?? '', area: p.area ?? '', circuit: p.circuit ?? '', tags: p.tags ?? [], crowd: p.crowd ?? '',
    duration: p.duration ?? '', overview: p.overview ?? '', whyFamous: p.whyFamous ?? '', bestTime: p.bestTime ?? '',
    history: p.history ?? '', historySourceUrl: p.historySourceUrl ?? '', notes: p.notes ?? '',
    mapQuery: p.mapQuery ?? '', officialUrl: p.officialUrl ?? '', nearby: p.nearby ?? [], hidden: !!p.hidden,
    expectedUpdatedAt: p.updatedAt,
  }
}

export default function AdminPlacePage() {
  return <AdminGate><PlaceEditor /></AdminGate>
}

function PlaceEditor() {
  const { id } = useParams()
  const isNew = !id
  const [search] = useSearchParams()
  const navigate = useNavigate()
  const loaded = useAsync(() => (id ? adminApi.place(id) : Promise.resolve(null)), [id])
  const homeId = loaded.data?.destinationId ?? search.get('destination') ?? ''
  const [draft, setDraft] = useState<PlaceInput | null>(null)
  // an existing place can move: the form then works in the destination picked (circuits, nearby places)
  const destinationId = draft?.destinationId || homeId
  const moving = !isNew && destinationId !== homeId
  const destination = useAsync(() => (homeId ? api.destination(homeId) : Promise.resolve(null)), [homeId])
  const allDestinations = useAsync(() => (isNew ? Promise.resolve([]) : api.destinations()), [isNew])
  const siblings = useAsync(() => (destinationId ? adminApi.places(destinationId) : Promise.resolve([])), [destinationId])
  const [photosDraft, setPhotosDraft] = useState<Photo[] | null>(null)
  const notice = (useLocation().state as { notice?: string } | null)?.notice
  const [tagsText, setTagsText] = useState<string | null>(null)
  const [idTouched, setIdTouched] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  useDocumentTitle(isNew ? 'New place' : loaded.data ? `Edit ${loaded.data.name}` : 'Admin')

  if (loaded.error) return <ErrorBox message={loaded.error} onRetry={loaded.reload} />
  if (loaded.loading && !loaded.data) return <Loading /> // a reload keeps the page (and open panels) on screen
  if (!destinationId) return <ErrorBox message="Open “New place” from a destination's admin page." />

  const value = draft ?? (loaded.data ? toInput(loaded.data) : EMPTY)
  const set = (patch: Partial<PlaceInput>) => setDraft({ ...value, ...patch })
  const circuits = [...new Set((siblings.data ?? []).map((s) => s.circuit))].sort()
  const others = (siblings.data ?? []).filter((s) => s.id !== id)
  const toggleNearby = (other: string) =>
    set({ nearby: value.nearby.includes(other) ? value.nearby.filter((n) => n !== other) : [...value.nearby, other] })

  const save = async (e: React.FormEvent) => {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      // the form and the photos are separate writes; the second starts from the version the first returned
      let placeId = id
      let version = loaded.data?.updatedAt
      if (isNew) {
        const created = await adminApi.createPlace({ ...value, destinationId })
        placeId = created.id
        version = created.updatedAt
      } else if (draft) {
        version = (await adminApi.updatePlace(placeId!, value)).updatedAt
      }
      if (photosDraft) {
        try {
          await adminApi.setPhotos(placeId!, photoItems(photosDraft), version)
        } catch (err) {
          if (!isNew) throw err
          navigate(`/admin/places/${placeId}`, { state: { notice: `“${value.name}” was created, but its photos were not saved: ${(err as Error).message}` } })
          return
        }
      }
      const where = moving ? (allDestinations.data ?? []).find((d) => d.id === destinationId)?.name ?? destinationId : null
      navigate(`/admin/destinations/${destinationId}`, { state: { notice: isNew ? `“${value.name}” created.` : where ? `“${value.name}” moved to ${where}.` : `“${value.name}” saved.` } })
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Save failed')
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <p className="crumbs">
        <Link to="/admin">Admin</Link> › <Link to={`/admin/destinations/${homeId}`}>{destination.data?.name ?? homeId}</Link> › {isNew ? 'New place' : loaded.data?.name}
      </p>
      <form className="panel admin" onSubmit={save}>
        <h1>{isNew ? 'New place' : `Edit ${loaded.data?.name}`}</h1>
        {notice && !draft && !photosDraft && <p className="notice" role="status">{notice}</p>}
        <div className="form-grid">
          <Field label="Name" required max={120} value={value.name}
            onChange={(name) => set({ name, ...(isNew && !idTouched ? { id: slugify(name) } : {}) })} />
          {isNew && (
            <Field label="Id (in the address)" required max={80} value={value.id ?? ''}
              hint="Lower-case words and hyphens. Cannot be changed later."
              onChange={(v) => { setIdTouched(true); set({ id: v }) }} />
          )}
          {!isNew && (
            <label>
              <span>Destination</span>
              <select value={destinationId}
                onChange={(e) => set({ destinationId: e.target.value === homeId ? undefined : e.target.value, nearby: e.target.value === homeId ? (loaded.data?.nearby ?? []) : [] })}>
                {(allDestinations.data ?? []).map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
                {!allDestinations.data && <option value={homeId}>{destination.data?.name ?? homeId}</option>}
              </select>
              <small className="muted">
                {moving
                  ? 'Saving moves the place, with its photos and history. Places it leaves behind stop listing it as nearby; pick a circuit and nearby places in the new destination.'
                  : 'To move the place to another destination, pick it here.'}
              </small>
            </label>
          )}
          <label>
            <span>Circuit<span className="req" aria-hidden> *</span></span>
            <input list="circuits" required maxLength={120} value={value.circuit} onChange={(e) => set({ circuit: e.target.value })} />
            <datalist id="circuits">{circuits.map((c) => <option key={c} value={c} />)}</datalist>
            <small className="muted">Groups places on the destination page. Pick one or type a new one.</small>
          </label>
          <Field label="Area" max={120} value={value.area} onChange={(area) => set({ area })} />
          <Field label="Typical visit" max={120} value={value.duration} placeholder="e.g. 1–2 hours" onChange={(duration) => set({ duration })} />
          <Field label="Crowds" max={200} value={value.crowd} placeholder="e.g. Busy on weekends" onChange={(crowd) => set({ crowd })} />
          <label className="wide">
            <span>Tags</span>
            <input maxLength={600} value={tagsText ?? value.tags.join(', ')} placeholder="Nature, Waterfall, Family"
              onChange={(e) => { setTagsText(e.target.value); set({ tags: e.target.value.split(',').map((t) => t.trim()).filter(Boolean) }) }} />
            <small className="muted">Separate with commas.</small>
          </label>
          <Field label="Overview" rows={3} max={2000} value={value.overview} onChange={(overview) => set({ overview })} />
          <Field label="Why it is famous" rows={3} max={4000} value={value.whyFamous} onChange={(whyFamous) => set({ whyFamous })} />
          <Field label="Best time to visit" rows={2} max={1000} value={value.bestTime} onChange={(bestTime) => set({ bestTime })} />
          <Field label="History" rows={5} max={8000} value={value.history} onChange={(history) => set({ history })} />
          <Field label="History source (URL)" type="url" max={500} value={value.historySourceUrl} onChange={(historySourceUrl) => set({ historySourceUrl })} />
          <Field label="Official website (URL)" type="url" max={500} value={value.officialUrl} onChange={(officialUrl) => set({ officialUrl })} />
          <Field label="Practical notes" rows={2} max={2000} value={value.notes} onChange={(notes) => set({ notes })} />
          <Field label="Maps search text" wide max={200} value={value.mapQuery} hint="What to search on the map. Empty = the place's name."
            onChange={(mapQuery) => set({ mapQuery })} />
        </div>
        <fieldset className="nearby-picker">
          <legend>Nearby places</legend>
          {siblings.loading && <Loading />}
          {others.length === 0 && !siblings.loading && <p className="muted">No other places in this destination yet.</p>}
          <div className="nearby-options">
            {others.map((o) => (
              <label key={o.id} className="check">
                <input type="checkbox" checked={value.nearby.includes(o.id)} onChange={() => toggleNearby(o.id)} /> {o.name}
              </label>
            ))}
          </div>
        </fieldset>
        <AdminPhotos max={20} photos={photosDraft ?? loaded.data?.photos ?? []} onChange={setPhotosDraft}
          suggest={isNew ? undefined : () => adminApi.placePhotoSuggestions(id)} />
        <label className="check">
          <input type="checkbox" checked={value.hidden} onChange={(e) => set({ hidden: e.target.checked })} />
          Hidden: keep it, but don't show it on the public site
        </label>
        {error && <ErrorBox message={error} onRetry={error.includes('changed by someone else') ? () => { setDraft(null); setPhotosDraft(null); setTagsText(null); setError(null); loaded.reload() } : undefined} />}
        <div className="row-actions">
          <button className="btn primary" disabled={busy}>{busy ? 'Saving…' : isNew ? 'Create place' : moving ? 'Move and save' : 'Save changes'}</button>
          <Link className="btn ghost" to={`/admin/destinations/${homeId}`}>Cancel</Link>
          {!isNew && !value.hidden && <Link className="btn ghost" to={`/places/${id}`}>View on site ↗</Link>}
        </div>
      </form>
      {!isNew && id && <HistoryPanel load={(limit) => adminApi.placeChanges(id, limit)} version={loaded.data?.updatedAt} />}
    </>
  )
}
