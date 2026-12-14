import { useState, type ImgHTMLAttributes } from 'react'
import { sized } from '../lib/images'

/** Image that falls back to a placeholder if it fails to load (e.g. remote host throttling). */
export default function Img({ src, width = 960, className, ...rest }: Omit<ImgHTMLAttributes<HTMLImageElement>, 'width'> & { src: string; width?: 330 | 500 | 960 }) {
  const [failed, setFailed] = useState(false)
  if (failed) return <div className={'placeholder ' + (className ?? '')} aria-hidden>🏞</div>
  return <img src={sized(src, width)} className={className} onError={() => setFailed(true)} {...rest} />
}
