import Img from './Img'
import { Link } from 'react-router-dom'
import MapsPhotoLink from './MapsPhotoLink'
import type { PlaceSummary } from '../lib/types'

interface Props {
  place: PlaceSummary
  selected: boolean
  onToggle: () => void
}

export default function PlaceCard({ place, selected, onToggle }: Props) {
  return (
    <article className={'place-card' + (selected ? ' selected' : '')}>
      {place.coverPhoto
        ? (
          <Link to={`/places/${place.id}`} className="card-photo">
            <Img src={place.coverPhoto.url} width={500} alt={place.coverPhoto.caption || place.name} loading="lazy" />
            {!!place.photoCount && place.photoCount > 1 && <span className="photo-count">{place.photoCount} photos</span>}
          </Link>
        )
        : (
          <div className="card-photo">
            <MapsPhotoLink query={[place.name, place.area].filter(Boolean).join(', ')} name={place.name} />
          </div>
        )}
      <div className="card-body">
        <div className="tags">{place.tags.map((t) => <span key={t} className="tag">{t}</span>)}</div>
        <h3><Link to={`/places/${place.id}`}>{place.name}</Link></h3>
        <p className="muted small">{place.area} · {place.duration}</p>
        <p className="overview">{place.overview}</p>
        <div className="card-actions">
          <Link to={`/places/${place.id}`} className="btn">Details</Link>
          <button className={selected ? 'btn primary' : 'btn'} onClick={onToggle} aria-pressed={selected}>
            {selected ? '✓ In your trip' : '+ Add to trip'}
          </button>
        </div>
      </div>
    </article>
  )
}
