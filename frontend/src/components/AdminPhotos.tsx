import { useState } from 'react'
import { adminApi } from '../lib/api'
import type { Photo, PhotoSuggestion } from '../lib/types'
import Img from './Img'

interface Props {
  photos: Photo[]
  onChange: (photos: Photo[]) => void
  /** 1 = a single photo (a destination's hero photo); otherwise a list whose first photo is the cover. */
  max: number
  /** "Find photos": candidates from Wikipedia and Commons. Absent for entries not saved yet. */
  suggest?: () => Promise<PhotoSuggestion[]>
}

/**
 * Photos are links to Wikimedia Commons. Pasting a link asks the API to look the file up, so what is shown here
 * (image, author, licence) is what Commons says, and non-free files are refused before anything is saved.
 */
export default function AdminPhotos({ photos, onChange, max, suggest }: Props) {
  const [link, setLink] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const single = max === 1
  const [found, setFound] = useState<PhotoSuggestion[] | null>(null)
  const [finding, setFinding] = useState(false)

  const find = async () => {
    if (!suggest) return
    setFinding(true)
    setError(null)
    try {
      setFound(await suggest())
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not find photos')
    } finally {
      setFinding(false)
    }
  }
  const pick = (photo: Photo) => onChange(single ? [photo] : [...photos, photo])
  const fresh = (found ?? []).filter((s) => !photos.some((p) => p.sourceUrl === s.photo.sourceUrl))
  const full = !single && photos.length >= max

  const add = async () => {
    if (!link.trim()) return
    setBusy(true)
    setError(null)
    try {
      const photo = await adminApi.lookupPhoto(link.trim())
      if (photos.some((p) => p.sourceUrl === photo.sourceUrl)) throw new Error('That photo is already in the list.')
      onChange(single ? [photo] : [...photos, photo])
      setLink('')
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Lookup failed')
    } finally {
      setBusy(false)
    }
  }
  const move = (from: number, to: number) => {
    const next = [...photos]
    const [p] = next.splice(from, 1)
    next.splice(to, 0, p)
    onChange(next)
  }
  const update = (i: number, patch: Partial<Photo>) => onChange(photos.map((p, j) => (j === i ? { ...p, ...patch } : p)))

  return (
    <fieldset className="photo-editor">
      <legend>{single ? 'Hero photo' : `Photos (${photos.length}/${max})`}</legend>
      <p className="muted small">
        Paste a Wikimedia Commons link: a file page (…/wiki/File:…), an image link, or a file name. Only freely
        licensed photos are accepted; the author and licence are shown with the photo.{!single && ' The first photo is the cover.'}
      </p>
      {photos.length > 0 && (
        <ol className="photo-list">
          {photos.map((p, i) => (
            <li key={p.sourceUrl}>
              <Img src={p.url} width={330} alt="" className="photo-thumb" />
              <div className="photo-meta">
                <label>
                  <span className="sr-only">Caption</span>
                  <input value={p.caption} maxLength={200} aria-label={`Caption of photo ${i + 1}`}
                    onChange={(e) => update(i, { caption: e.target.value })} />
                </label>
                <span className="muted small">
                  <a href={p.sourceUrl} target="_blank" rel="noreferrer">{p.credit}</a> · {p.license}
                </span>
                <div className="row-actions">
                  {!single && i === 0 && <span className="badge">Cover</span>}
                  {!single && i > 0 && <button type="button" className="btn small ghost" onClick={() => move(i, 0)}>Make cover</button>}
                  {!single && i > 0 && <button type="button" className="btn small ghost" aria-label={`Move photo ${i + 1} up`} onClick={() => move(i, i - 1)}>↑</button>}
                  {!single && i < photos.length - 1 && <button type="button" className="btn small ghost" aria-label={`Move photo ${i + 1} down`} onClick={() => move(i, i + 1)}>↓</button>}
                  <button type="button" className="btn small ghost danger" onClick={() => onChange(photos.filter((_, j) => j !== i))}>Remove</button>
                </div>
              </div>
            </li>
          ))}
        </ol>
      )}
      {(single || photos.length < max) && (
        <div className="photo-add">
          <input value={link} maxLength={1000} placeholder="Commons link or file name" aria-label="Wikimedia Commons link"
            onChange={(e) => setLink(e.target.value)}
            onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); void add() } }} />
          <button type="button" className="btn small" disabled={busy || !link.trim()} onClick={() => void add()}>
            {busy ? 'Looking up…' : single && photos.length ? 'Replace' : 'Add photo'}
          </button>
        </div>
      )}
      {suggest && (
        <div className="photo-find">
          <button type="button" className="btn small" disabled={finding} onClick={() => void find()}>
            {finding ? 'Searching Wikipedia and Commons…' : found ? 'Search again' : 'Find photos'}
          </button>
          {found && !finding && <button type="button" className="btn small ghost" onClick={() => setFound(null)}>Hide suggestions</button>}
        </div>
      )}
      {error && <p className="field-error" role="alert">{error}</p>}
      {found && !finding && (
        fresh.length === 0
          ? <p className="muted small">No more freely licensed photos found. Paste a Commons link instead.</p>
          : (
            <ul className="photo-suggestions" aria-label="Suggested photos">
              {fresh.map((s) => (
                <li key={s.photo.sourceUrl}>
                  <Img src={s.photo.url} width={330} alt={s.photo.caption} className="suggestion-img" loading="lazy" />
                  <div className="suggestion-meta">
                    <span className="suggestion-caption">{s.photo.caption}</span>
                    <span className="muted small">
                      <a href={s.photo.sourceUrl} target="_blank" rel="noreferrer">{s.photo.credit}</a> · {s.photo.license}
                    </span>
                    <span className="muted small">{s.foundIn}</span>
                    <button type="button" className="btn small" disabled={full} onClick={() => pick(s.photo)}>
                      {single ? 'Use this photo' : 'Add'}
                    </button>
                  </div>
                </li>
              ))}
            </ul>
          )
      )}
    </fieldset>
  )
}

