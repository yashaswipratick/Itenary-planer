export function addMinutes(hhmm: string | null, minutes: number | null): string | null {
  if (!hhmm || minutes == null) return null
  const [h, m] = hhmm.split(':').map(Number)
  const total = h * 60 + m + minutes
  if (total >= 24 * 60) return null
  return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`
}

export function formatDuration(minutes: number | null): string {
  if (!minutes) return ''
  const h = Math.floor(minutes / 60)
  const m = minutes % 60
  return [h ? `${h} h` : '', m ? `${m} min` : ''].filter(Boolean).join(' ')
}

/** Date of trip day n (1-based) as a readable label, if a start date is set. */
export function dayDate(startDate: string | null, dayNumber: number): string | null {
  if (!startDate) return null
  const d = new Date(startDate + 'T00:00:00')
  d.setDate(d.getDate() + dayNumber - 1)
  return d.toLocaleDateString(undefined, { weekday: 'short', day: 'numeric', month: 'short' })
}

export function sortByTime<T extends { startTime: string | null }>(stops: T[]): T[] {
  return [...stops].sort((a, b) => (a.startTime ?? '99:99').localeCompare(b.startTime ?? '99:99'))
}
