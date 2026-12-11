import type { ItineraryInput } from '../lib/types'

interface Props {
  value: ItineraryInput
  onChange: (v: ItineraryInput) => void
}

export default function TripForm({ value, onChange }: Props) {
  return (
    <div className="form-grid">
      <label>Trip name
        <input value={value.title} maxLength={120} required onChange={(e) => onChange({ ...value, title: e.target.value })} />
      </label>
      <label>Start date
        <input type="date" value={value.startDate ?? ''} onChange={(e) => onChange({ ...value, startDate: e.target.value || null })} />
      </label>
      <label>Travellers
        <input type="number" min={1} max={50} value={value.travellers ?? ''}
          onChange={(e) => onChange({ ...value, travellers: e.target.value ? Number(e.target.value) : null })} />
      </label>
      <label className="wide">Trip notes
        <textarea rows={2} maxLength={4000} value={value.notes ?? ''} placeholder="Stay, transport, bookings…"
          onChange={(e) => onChange({ ...value, notes: e.target.value || null })} />
      </label>
    </div>
  )
}
