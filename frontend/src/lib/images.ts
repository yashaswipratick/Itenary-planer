import type { Photo } from './types'

/** Wikimedia serves thumbnails at standard widths; ask for the smallest that fits. */
export function sized(url: string, width: 330 | 500 | 960): string {
  return url.replace(/\/(\d+)px-([^/]+)$/, `/${width}px-$2`)
}

/** The request body for saving: the server looks new links up again and keeps stored ones as they are. */
export function photoItems(photos: Photo[]) {
  return photos.map((p) => ({ sourceUrl: p.sourceUrl, caption: p.caption }))
}
