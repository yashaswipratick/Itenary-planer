import type { GapKind, Place, PlaceInput } from './types'

/**
 * A content pack: researched content for existing places, applied from Admin → Import content.
 * Only the fields listed in a place's `fields` change; photos are added after the existing ones.
 */
export interface ContentPack {
  places: PackPlace[]
}

export interface PackPlace {
  id: string
  fields: Partial<Record<TextField, string>> & { tags?: string[] }
  addPhotos: { sourceUrl: string; caption: string }[]
  markNoFreeSource: GapKind[]
}

export const TEXT_FIELDS = ['name', 'area', 'circuit', 'crowd', 'duration', 'overview', 'whyFamous', 'bestTime', 'history',
  'historySourceUrl', 'notes', 'mapQuery', 'officialUrl'] as const
export type TextField = typeof TEXT_FIELDS[number]
const GAPS: GapKind[] = ['PHOTOS', 'HISTORY']

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v)

/** Parses and checks a pack; throws an Error naming the first problem. */
export function parsePack(text: string): ContentPack {
  let raw: unknown
  try {
    raw = JSON.parse(text)
  } catch (e) {
    throw new Error('Not valid JSON: ' + (e instanceof Error ? e.message : String(e)))
  }
  if (!isObject(raw) || !Array.isArray(raw.places)) throw new Error('Expected an object with a "places" list.')
  const seen = new Set<string>()
  const places = raw.places.map((p, i): PackPlace => {
    const where = `places[${i}]`
    if (!isObject(p) || typeof p.id !== 'string' || !p.id) throw new Error(`${where}: needs an "id".`)
    if (seen.has(p.id)) throw new Error(`${where}: "${p.id}" appears twice.`)
    seen.add(p.id)
    for (const key of Object.keys(p)) {
      if (!['id', 'fields', 'addPhotos', 'markNoFreeSource'].includes(key)) throw new Error(`${where}: unknown key "${key}".`)
    }
    const fields: PackPlace['fields'] = {}
    if (p.fields !== undefined) {
      if (!isObject(p.fields)) throw new Error(`${where}.fields must be an object.`)
      for (const [k, v] of Object.entries(p.fields)) {
        if (k === 'tags') {
          if (!Array.isArray(v) || v.some((t) => typeof t !== 'string')) throw new Error(`${where}.fields.tags must be a list of text.`)
          fields.tags = v as string[]
        } else if ((TEXT_FIELDS as readonly string[]).includes(k)) {
          if (typeof v !== 'string') throw new Error(`${where}.fields.${k} must be text.`)
          fields[k as TextField] = v
        } else {
          throw new Error(`${where}.fields: "${k}" can't be imported.`)
        }
      }
    }
    const addPhotos = (p.addPhotos ?? []) as unknown
    if (!Array.isArray(addPhotos) || addPhotos.some((x) => !isObject(x) || typeof x.sourceUrl !== 'string' || (x.caption !== undefined && typeof x.caption !== 'string'))) {
      throw new Error(`${where}.addPhotos must be a list of { sourceUrl, caption }.`)
    }
    const marks = (p.markNoFreeSource ?? []) as unknown
    if (!Array.isArray(marks) || marks.some((g) => !GAPS.includes(g as GapKind))) {
      throw new Error(`${where}.markNoFreeSource may only hold "PHOTOS" and "HISTORY".`)
    }
    return {
      id: p.id, fields,
      addPhotos: (addPhotos as { sourceUrl: string; caption?: string }[]).map((x) => ({ sourceUrl: x.sourceUrl, caption: x.caption ?? '' })),
      markNoFreeSource: marks as GapKind[],
    }
  })
  return { places }
}

/** The place as an edit form would send it, with the pack's fields applied. */
export function mergedInput(place: Place, entry: PackPlace): PlaceInput {
  return {
    name: place.name ?? '', area: place.area ?? '', circuit: place.circuit ?? '', tags: place.tags ?? [], crowd: place.crowd ?? '',
    duration: place.duration ?? '', overview: place.overview ?? '', whyFamous: place.whyFamous ?? '', bestTime: place.bestTime ?? '',
    history: place.history ?? '', historySourceUrl: place.historySourceUrl ?? '', notes: place.notes ?? '',
    mapQuery: place.mapQuery ?? '', officialUrl: place.officialUrl ?? '', nearby: place.nearby ?? [], hidden: !!place.hidden,
    ...entry.fields,
    expectedUpdatedAt: place.updatedAt,
  }
}

/** Fields whose value the pack changes: [field, before, after]. */
export function fieldChanges(place: Place, entry: PackPlace): [string, string, string][] {
  const out: [string, string, string][] = []
  for (const [k, v] of Object.entries(entry.fields)) {
    const before = (place as unknown as Record<string, unknown>)[k]
    const b = Array.isArray(before) ? before.join(', ') : String(before ?? '')
    const a = Array.isArray(v) ? v.join(', ') : String(v)
    if (a !== b) out.push([k, b, a])
  }
  return out
}

const fileName = (url: string) => decodeURIComponent(url.split(/File:/)[1] ?? url).replace(/_/g, ' ')

/** Photos the pack adds that the place doesn't have yet. */
export function newPhotos(place: Place, entry: PackPlace) {
  const have = new Set(place.photos.map((p) => fileName(p.sourceUrl)))
  return entry.addPhotos.filter((p) => !have.has(fileName(p.sourceUrl)))
}
