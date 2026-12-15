import { useState } from 'react'
import { Link } from 'react-router-dom'
import { AdminGate } from '../components/AdminForm'
import { FIELD_LABELS } from '../lib/fieldLabels'
import { ErrorBox } from '../components/Status'
import { adminApi } from '../lib/api'
import { fieldChanges, mergedInput, newPhotos, parsePack, type ContentPack, type PackPlace } from '../lib/contentPack'
import { useDocumentTitle } from '../lib/hooks'
import { photoItems } from '../lib/images'
import type { Photo, Place } from '../lib/types'

interface Preview {
  entry: PackPlace
  place?: Place
  error?: string
  changes: [string, string, string][]
  photos: { sourceUrl: string; caption: string; photo?: Photo; error?: string }[]
  marks: PackPlace['markNoFreeSource']
  status?: 'applying' | 'done' | 'failed'
  result?: string
}

export default function AdminImportPage() {
  return <AdminGate><Importer /></AdminGate>
}

/** Paste a content pack, review every change, then apply it under your own sign-in (recorded in the edit history). */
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
      setError(e instanceof Error ? e.message : String(e))
      return
    }
    setBusy(true)
    // marks only make sense for gaps that are still open
    let gaps: Awaited<ReturnType<typeof adminApi.contentGaps>> = []
    try {
      gaps = await adminApi.contentGaps()
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not load the content gaps')
      setBusy(false)
      return
    }
    const out: Preview[] = []
    for (const entry of pack.places) {
      try {
        const place = await adminApi.place(entry.id)
        const photos: Preview['photos'] = []
        for (const p of newPhotos(place, entry)) {
          try {
            photos.push({ ...p, photo: await adminApi.lookupPhoto(p.sourceUrl) })
          } catch (e) {
            photos.push({ ...p, error: e instanceof Error ? e.message : 'Lookup failed' })
          }
        }
        const gap = gaps.find((g) => g.entityType === 'place' && g.id === entry.id)
        const marks = entry.markNoFreeSource.filter((g) => !gap?.accepted.includes(g)
          && (gap?.missing.some((m) => m.gap === g) || (g === 'PHOTOS' && !photos.some((x) => x.photo) && !place.photos.length)))
        out.push({ entry, place, changes: fieldChanges(place, entry), photos, marks })
      } catch (e) {
        out.push({ entry, error: e instanceof Error ? e.message : 'Could not load', changes: [], photos: [], marks: [] })
      }
      setPreviews([...out])
    }
    setBusy(false)
  }

  const update = (i: number, patch: Partial<Preview>) => setPreviews((ps) => ps && ps.map((p, j) => (j === i ? { ...p, ...patch } : p)))

  const apply = async () => {
    if (!previews) return
    setBusy(true)
    for (const [i, p] of previews.entries()) {
      if (!p.place || p.status === 'done' || p.error) continue
      const goodPhotos = p.photos.filter((x) => x.photo)
      if (!p.changes.length && !goodPhotos.length && !p.marks.length) continue
      update(i, { status: 'applying' })
      try {
        let place = p.place
        if (p.changes.length) place = await adminApi.updatePlace(place.id, mergedInput(place, p.entry))
        if (goodPhotos.length) {
          place = await adminApi.setPhotos(place.id, [...photoItems(place.photos),
            ...goodPhotos.map((x) => ({ sourceUrl: x.sourceUrl, caption: x.caption || x.photo?.caption || '' }))], place.updatedAt)
        }
        for (const g of p.marks) await adminApi.setGapAccepted('place', place.id, g, true)
        update(i, { status: 'done', result: 'Applied' })
      } catch (e) {
        update(i, { status: 'failed', result: e instanceof Error ? e.message : 'Failed' })
      }
    }
    setBusy(false)
  }

  const pending = previews?.filter((p) => p.place && !p.error && p.status !== 'done'
    && (p.changes.length || p.photos.some((x) => x.photo) || p.marks.length)).length ?? 0
  const done = previews?.filter((p) => p.status === 'done').length ?? 0

  return (
    <div className="panel admin import-page">
      <nav className="crumbs"><Link to="/admin">← Admin</Link></nav>
      <h1>Import content</h1>
      <p className="muted">
        Paste a content pack (JSON) to update existing places. Nothing changes until you review the preview and click
        <b> Apply</b>; every change is recorded in the edit history under your name.
      </p>
      <label className="wide">
        <span>Content pack</span>
        <textarea rows={8} value={text} onChange={(e) => setText(e.target.value)} spellCheck={false} className="mono" placeholder='{ "places": [ … ] }' />
      </label>
      <div className="row-actions">
        <label className="btn ghost file-btn">
          Load file…
          <input type="file" accept="application/json,.json" hidden onChange={async (e) => { const f = e.target.files?.[0]; if (f) setText(await f.text()) }} />
        </label>
        <button type="button" className="btn" disabled={busy || !text.trim()} onClick={() => void preview()}>Preview</button>
        {previews && <button type="button" className="btn primary" disabled={busy || pending === 0} onClick={() => void apply()}>
          {busy ? 'Working…' : `Apply ${pending} place${pending === 1 ? '' : 's'}`}</button>}
        {previews && done > 0 && <span className="muted small">{done} applied</span>}
      </div>
      {error && <ErrorBox message={error} />}

      {previews && (
        <ol className="import-list">
          {previews.map((p) => (
            <li key={p.entry.id} className={'import-item ' + (p.status ?? '')}>
              <div className="import-head">
                <b>{p.place ? <Link to={`/admin/places/${p.place.id}`}>{p.place.name}</Link> : p.entry.id}</b>
                {p.status && <span className={'badge ' + (p.status === 'failed' ? 'danger-badge' : 'muted-badge')}>{p.status === 'applying' ? 'Applying…' : p.result}</span>}
              </div>
              {p.error && <p className="error small">{p.error}</p>}
              {!p.error && !p.changes.length && !p.photos.length && !p.marks.length && <p className="muted small">Nothing to change.</p>}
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
              {p.photos.length > 0 && (
                <ul className="import-photos">
                  {p.photos.map((x) => (
                    <li key={x.sourceUrl}>
                      {x.photo ? <img src={x.photo.url} alt={x.caption} loading="lazy" /> : <div className="placeholder" aria-hidden>⚠</div>}
                      <small>{x.photo ? `${x.photo.credit} · ${x.photo.license}` : x.error}</small>
                    </li>
                  ))}
                </ul>
              )}
              {p.marks.length > 0 && <p className="muted small">Mark “no free source”: {p.marks.map((g) => g.toLowerCase()).join(', ')}</p>}
            </li>
          ))}
        </ol>
      )}
    </div>
  )
}
