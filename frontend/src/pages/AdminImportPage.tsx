import { useState } from 'react'
import { Link } from 'react-router-dom'
import { AdminGate } from '../components/AdminForm'
import { ErrorBox } from '../components/Status'
import { adminApi, api, ApiError } from '../lib/api'
import {
  cannotCreateDestination, cannotCreatePlace, destinationInput, isMove, fieldChanges, newPhotos, parsePack, placeInput, sameFile,
  type ContentPack, type PackDestination, type PackPlace,
} from '../lib/contentPack'
import { FIELD_LABELS } from '../lib/fieldLabels'
import { useDocumentTitle } from '../lib/hooks'
import { photoItems } from '../lib/images'
import type { ContentGapItem, Destination, GapKind, Photo, Place } from '../lib/types'

type Status = { status?: 'applying' | 'done' | 'failed'; result?: string }
type LookedUp = { sourceUrl: string; caption: string; photo?: Photo; error?: string }

interface DestinationPreview extends Status {
  kind: 'destination'
  entry: PackDestination
  current?: Destination
  isNew: boolean
  error?: string
  changes: [string, string, string][]
  hero?: LookedUp
}

interface PlacePreview extends Status {
  kind: 'place'
  entry: PackPlace
  current?: Place
  isNew: boolean
  error?: string
  changes: [string, string, string][]
  photos: LookedUp[]
  marks: GapKind[]
  nearbyLater: boolean
}

type Preview = DestinationPreview | PlacePreview

const notFound = (e: unknown) => e instanceof ApiError && e.status === 404
const message = (e: unknown, fallback: string) => (e instanceof Error ? e.message : fallback)

async function lookUp(p: { sourceUrl: string; caption: string }): Promise<LookedUp> {
  try {
    return { ...p, photo: await adminApi.lookupPhoto(p.sourceUrl) }
  } catch (e) {
    return { ...p, error: message(e, 'Lookup failed') }
  }
}

function hasWork(p: Preview) {
  if (p.error || p.status === 'done') return false
  return p.kind === 'destination'
    ? p.isNew || p.changes.length > 0 || !!p.hero?.photo
    : p.isNew || p.changes.length > 0 || p.photos.some((x) => x.photo) || p.marks.length > 0 || p.nearbyLater
}

export default function AdminImportPage() {
  return <AdminGate><Importer /></AdminGate>
}

/**
 * Paste a content pack, review every change, then apply it under your own sign-in (recorded in the edit history).
 * Destinations and places the pack names that don't exist yet are created.
 */
function Importer() {
  useDocumentTitle('Import content')
  const [text, setText] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [previews, setPreviews] = useState<Preview[] | null>(null)
  const [busy, setBusy] = useState(false)

  const preview = async () => {
    setError(null)
    setPreviews(null)
    let pack: ContentPack
    try {
      pack = parsePack(text)
    } catch (e) {
      setError(message(e, String(e)))
      return
    }
    setBusy(true)
    let gaps: ContentGapItem[] = []
    try {
      gaps = await adminApi.contentGaps()
    } catch (e) {
      setError(message(e, 'Could not load the content gaps'))
      setBusy(false)
      return
    }
    const out: Preview[] = []
    const known = new Set<string>()

    for (const entry of pack.destinations) {
      try {
        let current: Destination | undefined
        try {
          current = await api.destination(entry.id)
        } catch (e) {
          if (!notFound(e)) throw e
        }
        const isNew = !current
        const problem = isNew ? cannotCreateDestination(entry) : null
        const hero = entry.heroPhoto && !(current?.heroPhoto && sameFile(current.heroPhoto.sourceUrl, entry.heroPhoto.sourceUrl))
          ? await lookUp(entry.heroPhoto) : undefined
        if (!problem) known.add(entry.id)
        out.push({ kind: 'destination', entry, current, isNew, error: problem ?? undefined, changes: fieldChanges(current, entry.fields), hero })
      } catch (e) {
        out.push({ kind: 'destination', entry, isNew: false, error: message(e, 'Could not load'), changes: [] })
      }
      setPreviews([...out])
    }

    for (const entry of pack.places) {
      try {
        let current: Place | undefined
        try {
          current = await adminApi.place(entry.id)
        } catch (e) {
          if (!notFound(e)) throw e
        }
        const isNew = !current
        let problem: string | null = null
        const moving = isMove(current, entry)
        if ((isNew || moving) && entry.destinationId && !known.has(entry.destinationId)) {
          try {
            await api.destination(entry.destinationId)
            known.add(entry.destinationId)
          } catch (e) {
            if (!notFound(e)) throw e
          }
        }
        if (isNew) problem = cannotCreatePlace(entry, !!entry.destinationId && known.has(entry.destinationId))
        else if (moving && !known.has(entry.destinationId!)) problem = `Move: destination "${entry.destinationId}" doesn't exist and isn't in this pack.`
        const photos: LookedUp[] = []
        for (const p of newPhotos(current, entry)) photos.push(await lookUp(p))
        const { nearby, ...fields } = entry.fields
        const changes = fieldChanges(current, isNew ? entry.fields : fields)
        const nearbyChange = !!nearby && fieldChanges(current, { nearby }).length > 0
        if (!isNew && nearbyChange) changes.push(...fieldChanges(current, { nearby }))
        if (moving) changes.unshift(['destination', current!.destinationId, entry.destinationId!])
        // marks only make sense for gaps that stay open
        const gap = gaps.find((g) => g.entityType === 'place' && g.id === entry.id)
        const willHavePhotos = (current?.photos.length ?? 0) > 0 || photos.some((x) => x.photo)
        const history = entry.fields.history ?? current?.history ?? ''
        const source = entry.fields.historySourceUrl ?? current?.historySourceUrl ?? ''
        const marks = entry.markNoFreeSource.filter((g) => !gap?.accepted.includes(g)
          && (g === 'PHOTOS' ? !willHavePhotos : !history.trim() || !source.trim()))
        out.push({ kind: 'place', entry, current, isNew, error: problem ?? undefined, changes, photos, marks, nearbyLater: nearbyChange })
      } catch (e) {
        out.push({ kind: 'place', entry, isNew: false, error: message(e, 'Could not load'), changes: [], photos: [], marks: [], nearbyLater: false })
      }
      setPreviews([...out])
    }
    setBusy(false)
  }

  const update = (i: number, patch: Partial<Status>) =>
    setPreviews((ps) => ps && ps.map((p, j) => (j === i ? ({ ...p, ...patch } as Preview) : p)))

  const apply = async () => {
    if (!previews) return
    setBusy(true)
    const failed = new Set<string>()
    // 1. destinations, 2. places (without nearby: those may not exist yet), 3. nearby links
    for (const [i, p] of previews.entries()) {
      if (p.kind !== 'destination' || !hasWork(p)) continue
      update(i, { status: 'applying' })
      try {
        let d = p.current
        if (p.isNew || p.changes.length) {
          d = p.isNew ? await adminApi.createDestination(destinationInput(undefined, p.entry))
            : await adminApi.updateDestination(p.entry.id, destinationInput(d, p.entry))
        }
        if (p.hero?.photo && d) await adminApi.setHeroPhoto(d.id, { sourceUrl: p.hero.sourceUrl, caption: p.hero.caption || p.hero.photo.caption }, d.updatedAt)
        update(i, { status: 'done', result: p.isNew ? 'Created' : 'Applied' })
      } catch (e) {
        failed.add(p.entry.id)
        update(i, { status: 'failed', result: message(e, 'Failed') })
      }
    }
    const linkLater: [number, PlacePreview][] = []
    // moving a place unlinks it from the places it leaves behind, which changes their version: those are re-read
    const unlinkedByThisApply = new Set<string>()
    for (const [i, p] of previews.entries()) {
      if (p.kind !== 'place' || !hasWork(p)) continue
      if (p.isNew && p.entry.destinationId && failed.has(p.entry.destinationId)) {
        update(i, { status: 'failed', result: 'Its destination could not be created' })
        continue
      }
      update(i, { status: 'applying' })
      try {
        let place = p.current
        if (!p.isNew && unlinkedByThisApply.has(p.entry.id)) place = await adminApi.place(p.entry.id)
        if (p.isNew) place = await adminApi.createPlace(placeInput(undefined, p.entry, false))
        else if (p.changes.some(([f]) => f !== 'nearby')) place = await adminApi.updatePlace(p.entry.id, placeInput(place, p.entry, false))
        if (p.current && isMove(p.current, p.entry)) {
          for (const q of previews) {
            if (q.kind === 'place' && q.current?.destinationId === p.current.destinationId && q.current.nearby.includes(p.entry.id)) {
              unlinkedByThisApply.add(q.entry.id)
            }
          }
        }
        const good = p.photos.filter((x) => x.photo)
        if (good.length && place) {
          place = await adminApi.setPhotos(place.id, [...photoItems(place.photos),
            ...good.map((x) => ({ sourceUrl: x.sourceUrl, caption: x.caption || x.photo?.caption || '' }))], place.updatedAt)
        }
        for (const g of p.marks) await adminApi.setGapAccepted('place', p.entry.id, g, true)
        if (p.nearbyLater) linkLater.push([i, p])
        else update(i, { status: 'done', result: p.isNew ? 'Created' : 'Applied' })
      } catch (e) {
        update(i, { status: 'failed', result: message(e, 'Failed') })
      }
    }
    for (const [i, p] of linkLater) {
      try {
        const place = await adminApi.place(p.entry.id)
        await adminApi.updatePlace(place.id, placeInput(place, p.entry, true))
        update(i, { status: 'done', result: p.isNew ? 'Created' : 'Applied' })
      } catch (e) {
        update(i, { status: 'failed', result: 'Saved, but nearby places failed: ' + message(e, 'error') })
      }
    }
    setBusy(false)
  }

  const pending = previews?.filter(hasWork).length ?? 0
  const done = previews?.filter((p) => p.status === 'done').length ?? 0
  const created = previews?.filter((p) => p.isNew && !p.error).length ?? 0

  return (
    <div className="panel admin import-page">
      <nav className="crumbs"><Link to="/admin">← Admin</Link></nav>
      <h1>Import content</h1>
      <p className="muted">
        Paste a content pack (JSON) to create or update destinations and places. Nothing changes until you review the
        preview and click <b>Apply</b>; every change is recorded in the edit history under your name.
      </p>
      <label className="wide">
        <span>Content pack</span>
        <textarea rows={8} value={text} onChange={(e) => setText(e.target.value)} spellCheck={false} className="mono"
          placeholder='{ "destinations": [ … ], "places": [ … ] }' />
      </label>
      <div className="row-actions">
        <label className="btn ghost file-btn">
          Load file…
          <input type="file" accept="application/json,.json" hidden onChange={async (e) => { const f = e.target.files?.[0]; if (f) setText(await f.text()) }} />
        </label>
        <button type="button" className="btn" disabled={busy || !text.trim()} onClick={() => void preview()}>Preview</button>
        {previews && (
          <button type="button" className="btn primary" disabled={busy || pending === 0} onClick={() => void apply()}>
            {busy ? 'Working…' : `Apply ${pending} item${pending === 1 ? '' : 's'}`}
          </button>
        )}
        {previews && created > 0 && !done && <span className="muted small">{created} new</span>}
        {previews && done > 0 && <span className="muted small">{done} applied</span>}
      </div>
      {error && <ErrorBox message={error} />}

      {previews && (
        <ol className="import-list">
          {previews.map((p) => (
            <li key={p.kind + p.entry.id} className={'import-item ' + (p.status ?? '')}>
              <div className="import-head">
                <b>
                  {p.current && p.kind === 'place' && <Link to={`/admin/places/${p.current.id}`}>{p.current.name}</Link>}
                  {p.current && p.kind === 'destination' && <Link to={`/admin/destinations/${p.current.id}`}>{p.current.name}</Link>}
                  {!p.current && (p.entry.fields.name || p.entry.id)}
                </b>
                <span className="muted small">{p.kind === 'destination' ? 'Destination' : 'Place'}</span>
                {p.isNew && !p.error && <span className="badge">New</span>}
                {p.status && <span className={'badge ' + (p.status === 'failed' ? 'danger-badge' : 'muted-badge')}>{p.status === 'applying' ? 'Applying…' : p.result}</span>}
              </div>
              {p.error && <p className="error small">{p.error}</p>}
              {!p.error && !hasWork(p) && !p.status && <p className="muted small">Nothing to change.</p>}
              {p.changes.length > 0 && (
                <details>
                  <summary>{p.changes.length} field{p.changes.length === 1 ? '' : 's'}: {p.changes.map(([f]) => FIELD_LABELS[f] ?? f).join(', ')}</summary>
                  <div className="admin-table-wrap">
                    <table className="change-table">
                      <thead><tr><th>Field</th><th>Before</th><th>After</th></tr></thead>
                      <tbody>{p.changes.map(([f, b, a]) => (
                        <tr key={f}><th scope="row">{FIELD_LABELS[f] ?? f}</th><td className="before">{b || <i className="muted">empty</i>}</td><td className="after">{a || <i className="muted">empty</i>}</td></tr>
                      ))}</tbody>
                    </table>
                  </div>
                </details>
              )}
              {(p.kind === 'place' ? p.photos : p.hero ? [p.hero] : []).length > 0 && (
                <ul className="import-photos">
                  {(p.kind === 'place' ? p.photos : [p.hero as LookedUp]).map((x) => (
                    <li key={x.sourceUrl}>
                      {x.photo ? <img src={x.photo.url} alt={x.caption} loading="lazy" /> : <div className="placeholder" aria-hidden>⚠</div>}
                      <small>{p.kind === 'destination' && 'Hero photo · '}{x.photo ? `${x.photo.credit} · ${x.photo.license}` : x.error}</small>
                    </li>
                  ))}
                </ul>
              )}
              {p.kind === 'place' && p.marks.length > 0 && <p className="muted small">Mark “no free source”: {p.marks.map((g) => g.toLowerCase()).join(', ')}</p>}
            </li>
          ))}
        </ol>
      )}
    </div>
  )
}
