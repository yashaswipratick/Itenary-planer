import { mapsSearchUrl } from '../lib/api'

interface Props {
  /** What to search for on Google Maps. */
  query: string
  name: string
  big?: boolean
  className?: string
}

/** Stands in for a photo we don't have: opens the place on Google Maps, where visitors' photos are shown. */
export default function MapsPhotoLink({ query, name, big, className = '' }: Props) {
  return (
    <a className={`placeholder maps-photo${big ? ' big' : ''} ${className}`.trim()} href={mapsSearchUrl(query)}
      target="_blank" rel="noreferrer" aria-label={`See photos of ${name} on Google Maps (opens in a new tab)`}>
      <span aria-hidden className="maps-photo-icon">📍</span>
      <span className="maps-photo-text">See photos on Google Maps ↗</span>
    </a>
  )
}
