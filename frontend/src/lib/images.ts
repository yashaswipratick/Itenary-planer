/** Wikimedia serves thumbnails at standard widths; ask for the smallest that fits. */
export function sized(url: string, width: 330 | 500 | 960): string {
  return url.replace(/\/(\d+)px-([^/]+)$/, `/${width}px-$2`)
}
