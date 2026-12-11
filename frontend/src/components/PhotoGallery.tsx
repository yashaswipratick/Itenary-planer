import Img from './Img'
import { useState } from 'react'
import type { Photo } from '../lib/types'

export function PhotoCredit({ photo }: { photo: Photo }) {
  return (
    <span className="credit">
      <a href={photo.sourceUrl} target="_blank" rel="noreferrer">{photo.credit}</a> · {photo.license}
    </span>
  )
}

export default function PhotoGallery({ photos, name }: { photos: Photo[]; name: string }) {
  const [active, setActive] = useState(0)
  if (photos.length === 0) {
    return (
      <div className="gallery empty">
        <div className="placeholder big" aria-hidden>🏞</div>
        <p>No freely licensed photos of {name} yet.</p>
      </div>
    )
  }
  const photo = photos[Math.min(active, photos.length - 1)]
  return (
    <figure className="gallery">
      <div className="gallery-main">
        <Img key={photo.url} src={photo.url} alt={photo.caption || name} />
      </div>
      <figcaption>
        <span>{photo.caption}</span>
        <PhotoCredit photo={photo} />
      </figcaption>
      {photos.length > 1 && (
        <div className="thumbs" role="tablist" aria-label="Photos">
          {photos.map((p, i) => (
            <button key={p.url} role="tab" aria-selected={i === active} className={i === active ? 'active' : ''}
              onClick={() => setActive(i)} aria-label={`Photo ${i + 1}: ${p.caption}`}>
              <Img src={p.url} width={330} alt="" loading="lazy" />
            </button>
          ))}
        </div>
      )}
    </figure>
  )
}
