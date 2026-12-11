import { Link } from 'react-router-dom'
import { useSelection } from '../lib/selection'

export default function SelectionTray({ destinationId }: { destinationId: string }) {
  const sel = useSelection()
  const count = sel.selected(destinationId).length
  if (count === 0) return null
  return (
    <div className="tray" role="region" aria-label="Trip shortlist">
      <span><b>{count}</b> {count === 1 ? 'place' : 'places'} picked</span>
      <button className="btn ghost" onClick={() => sel.clear(destinationId)}>Clear</button>
      <Link className="btn primary" to={`/plan/${destinationId}`}>Plan itinerary →</Link>
    </div>
  )
}
