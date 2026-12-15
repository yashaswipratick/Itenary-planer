import { useState } from 'react'
import { Link } from 'react-router-dom'
import { adminApi } from '../lib/api'
import { useAsync } from '../lib/hooks'
import type { ContentGapItem, GapKind } from '../lib/types'
import { ErrorBox, Loading } from './Status'

const LABEL: Record<GapKind, string> = { PHOTOS: 'Photos', HISTORY: 'History' }

const open = (i: ContentGapItem) => i.missing.filter((m) => !i.accepted.includes(m.gap))

/**
 * What content is missing, linked to the editors. A gap with no freely licensed source anywhere can be marked
 * "no free source" so the list shows only what can still be filled.
 */
export default function ContentGaps() {
  const gaps = useAsync(() => adminApi.contentGaps(), [])
  const [showMarked, setShowMarked] = useState(false)
  const [busy, setBusy] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  if (gaps.error) return <ErrorBox message={gaps.error} onRetry={gaps.reload} />
  if (!gaps.data) return <Loading />
  const items = gaps.data
  const toFill = items.reduce((n, i) => n + open(i).length, 0)
  const marked = items.reduce((n, i) => n + i.accepted.filter((g) => i.missing.some((m) => m.gap === g)).length, 0)
  const shown = showMarked ? items : items.filter((i) => open(i).length > 0)

  const mark = async (i: ContentGapItem, gap: GapKind, accepted: boolean) => {
    const key = `${i.entityType}/${i.id}/${gap}`
    setBusy(key)
    setError(null)
    try {
      await adminApi.setGapAccepted(i.entityType, i.id, gap, accepted)
      gaps.reload()
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not update the gap')
    } finally {
      setBusy(null)
    }
  }

  return (
    <>
      <p className="muted small gaps-summary">
        {toFill === 0 ? 'Nothing left to fill.' : `${toFill} gap${toFill === 1 ? '' : 's'} to fill`}
        {marked > 0 && ` · ${marked} marked “no free source”`}
        {marked > 0 && (
          <label className="check inline">
            <input type="checkbox" checked={showMarked} onChange={(e) => setShowMarked(e.target.checked)} /> show them
          </label>
        )}
      </p>
      {error && <ErrorBox message={error} />}
      {shown.length > 0 && (
        <div className="admin-table-wrap">
          <table className="admin-table gaps-table">
            <thead><tr><th>Where</th><th>Missing</th><th aria-label="Actions" /></tr></thead>
            <tbody>
              {shown.map((i) => (
                <tr key={`${i.entityType}/${i.id}`}>
                  <td>
                    <Link to={i.entityType === 'place' ? `/admin/places/${i.id}` : `/admin/destinations/${i.id}`}><b>{i.name}</b></Link>
                    {i.hidden && <span className="badge muted-badge">Hidden</span>}
                    <div className="muted small">{i.entityType === 'destination' ? 'Destination' : i.destinationName}</div>
                  </td>
                  <td>
                    <ul className="gap-chips">
                      {i.missing.map((m) => (
                        <li key={m.gap} className={i.accepted.includes(m.gap) ? 'gap accepted' : 'gap'}>
                          {m.detail}{i.accepted.includes(m.gap) && <span className="small"> · no free source</span>}
                        </li>
                      ))}
                    </ul>
                  </td>
                  <td>
                    <div className="row-actions">
                      {i.missing.map((m) => {
                        const accepted = i.accepted.includes(m.gap)
                        const key = `${i.entityType}/${i.id}/${m.gap}`
                        return (
                          <button key={m.gap} type="button" className="btn small ghost" disabled={busy === key}
                            title={accepted ? 'List this gap again' : 'There is no freely licensed source: stop listing this gap'}
                            onClick={() => void mark(i, m.gap, !accepted)}>
                            {busy === key ? '…' : accepted ? `Reopen ${LABEL[m.gap].toLowerCase()}` : `No free ${LABEL[m.gap].toLowerCase()}`}
                          </button>
                        )
                      })}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}
