import { useState } from 'react'
import { Link } from 'react-router-dom'
import type { Change } from '../lib/types'
import { useAsync } from '../lib/hooks'
import { ErrorBox, Loading } from './Status'

const FIELD_LABELS: Record<string, string> = {
  name: 'Name', country: 'Country', state: 'State / region', tagline: 'Tagline', summary: 'About',
  bestTime: 'Best time to visit', historySourceUrl: 'History source', heroPhoto: 'Hero photo', area: 'Area',
  circuit: 'Circuit', tags: 'Tags', crowd: 'Crowds', duration: 'Typical visit', overview: 'Overview',
  whyFamous: 'Why it is famous', history: 'History', notes: 'Practical notes', mapQuery: 'Maps search text',
  officialUrl: 'Official website', nearby: 'Nearby places', photos: 'Photos', visibility: 'Visibility',
  noFreeSource: 'Marked “no free source”',
}

const ACTIONS: Record<Change['action'], string> = {
  CREATED: 'created', EDITED: 'edited', HIDDEN: 'hid', SHOWN: 'showed again',
  PHOTOS: 'changed the photos of', HERO_PHOTO: 'changed the hero photo of', GAPS: 'updated the content gaps of',
}

const RELATIVE = new Intl.RelativeTimeFormat(undefined, { numeric: 'auto' })

/** "5 minutes ago", "yesterday"; the exact time is in the tooltip. */
function ago(iso: string): string {
  const seconds = (new Date(iso).getTime() - Date.now()) / 1000
  const steps: [Intl.RelativeTimeFormatUnit, number][] = [['second', 60], ['minute', 60], ['hour', 24], ['day', 30], ['month', 12], ['year', Infinity]]
  let value = seconds
  for (const [unit, size] of steps) {
    if (Math.abs(value) < size) return RELATIVE.format(Math.round(value), unit)
    value /= size
  }
  return iso
}

function entityLink(c: Change) {
  return c.entityType === 'place' ? `/admin/places/${c.entityId}` : `/admin/destinations/${c.entityId}`
}

/** A list of edits: who, when, what kind; open one to see each field before and after. */
export function ChangeList({ changes, showEntity }: { changes: Change[]; showEntity: boolean }) {
  if (changes.length === 0) return <p className="muted">No changes recorded yet.</p>
  return (
    <ol className="change-list">
      {changes.map((c) => (
        <li key={c.id}>
          <details>
            <summary>
              <time dateTime={c.at} title={new Date(c.at).toLocaleString()}>{ago(c.at)}</time>
              {' · '}<b>{c.editor}</b> {ACTIONS[c.action] ?? 'edited'}{' '}
              {showEntity
                ? <Link to={entityLink(c)}>{c.entityName ?? c.entityId}</Link>
                : <span>{c.entityType === 'place' ? 'this place' : 'this destination'}</span>}
              {showEntity && <span className="muted small"> ({c.entityType})</span>}
              <span className="muted small"> · {c.changes.map((f) => FIELD_LABELS[f.field] ?? f.field).join(', ')}</span>
            </summary>
            <table className="change-table">
              <thead><tr><th>Field</th><th>Before</th><th>After</th></tr></thead>
              <tbody>
                {c.changes.map((f) => (
                  <tr key={f.field}>
                    <th scope="row">{FIELD_LABELS[f.field] ?? f.field}</th>
                    <td className="was">{f.before ?? <span className="muted">(empty)</span>}</td>
                    <td className="now">{f.after ?? <span className="muted">(empty)</span>}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </details>
        </li>
      ))}
    </ol>
  )
}

/** Loads and shows changes; reloads when {@code version} changes (e.g. after a save). */
export function ChangeFeed({ load, showEntity, version }: { load: (limit: number) => Promise<Change[]>; showEntity: boolean; version?: unknown }) {
  const [limit, setLimit] = useState(20)
  const changes = useAsync(() => load(limit), [limit, version])
  if (changes.error) return <ErrorBox message={changes.error} onRetry={changes.reload} />
  if (!changes.data) return <Loading />
  return (
    <>
      <ChangeList changes={changes.data} showEntity={showEntity} />
      {changes.data.length === limit && limit < 200 && (
        <button type="button" className="btn small ghost" onClick={() => setLimit(Math.min(200, limit * 5))}>Show more</button>
      )}
    </>
  )
}

/** A closed "History" panel that loads only when opened. */
export function HistoryPanel({ load, version }: { load: (limit: number) => Promise<Change[]>; version?: unknown }) {
  const [open, setOpen] = useState(false)
  return (
    <details className="panel admin history-panel" onToggle={(e) => setOpen((e.target as HTMLDetailsElement).open)}>
      <summary><h2>History</h2><span className="muted small">Who changed what, and when</span></summary>
      {open && <ChangeFeed load={load} showEntity={false} version={version} />}
    </details>
  )
}
