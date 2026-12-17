import type { Destination, DestinationInput, GapKind, Place, PlaceInput } from './types'

/**
 * A content pack: researched content applied from Admin → Import content. Destinations and places that don't exist
 * yet are created; existing ones change only in the fields the pack lists, and photos are added after existing ones.
 */
export interface ContentPack {
  destinations: PackDestination[]
  places: PackPlace[]
}

export interface PackDestination {
  id: string
  fields: Partial<Record<DestinationField, string>>
  heroPhoto: { sourceUrl: string; caption: string } | null
}

export interface PackPlace {
  id: string
  /** Needed to create a place. For an existing place, a different destination moves it there. */
  destinationId: string | null
  fields: Partial<Record<TextField, string>> & { tags?: string[]; nearby?: string[] }
  addPhotos: { sourceUrl: string; caption: string }[]
  markNoFreeSource: GapKind[]
}

export const TEXT_FIELDS = ['name', 'area', 'circuit', 'crowd', 'duration', 'overview', 'whyFamous', 'bestTime', 'history',
  'historySourceUrl', 'notes', 'mapQuery', 'officialUrl'] as const
export type TextField = typeof TEXT_FIELDS[number]
export const DESTINATION_FIELDS = ['name', 'country', 'state', 'district', 'tagline', 'summary', 'bestTime', 'historySourceUrl'] as const
export type DestinationField = typeof DESTINATION_FIELDS[number]
const GAPS: GapKind[] = ['PHOTOS', 'HISTORY']
const ID = /^[a-z0-9]+(?:-[a-z0-9]+)*$/

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v)
const isTextList = (v: unknown): v is string[] => Array.isArray(v) && v.every((t) => typeof t === 'string')

function onlyKeys(o: Record<string, unknown>, allowed: string[], where: string) {
  for (const key of Object.keys(o)) if (!allowed.includes(key)) throw new Error(`${where}: unknown key "${key}".`)
}

function photo(v: unknown, where: string): { sourceUrl: string; caption: string } {
  if (!isObject(v) || typeof v.sourceUrl !== 'string' || (v.caption !== undefined && typeof v.caption !== 'string')) {
    throw new Error(`${where} must be { sourceUrl, caption }.`)
  }
  return { sourceUrl: v.sourceUrl, caption: (v.caption as string | undefined) ?? '' }
}

function id(v: unknown, where: string): string {
  if (typeof v !== 'string' || !ID.test(v)) throw new Error(`${where}: needs an "id" of lowercase letters, digits and dashes.`)
  return v
}

/** Parses and checks a pack; throws an Error naming the first problem. */
export function parsePack(text: string): ContentPack {
  let raw: unknown
  try {
    raw = JSON.parse(text)
  } catch (e) {
    throw new Error('Not valid JSON: ' + (e instanceof Error ? e.message : String(e)))
  }
  if (!isObject(raw)) throw new Error('Expected an object with "destinations" and/or "places" lists.')
  onlyKeys(raw, ['destinations', 'places'], 'pack')
  if (raw.destinations !== undefined && !Array.isArray(raw.destinations)) throw new Error('"destinations" must be a list.')
  if (raw.places !== undefined && !Array.isArray(raw.places)) throw new Error('"places" must be a list.')
  if (!raw.destinations && !raw.places) throw new Error('Expected an object with "destinations" and/or "places" lists.')

  const seen = new Set<string>()
  const destinations = ((raw.destinations ?? []) as unknown[]).map((d, i): PackDestination => {
    const where = `destinations[${i}]`
    if (!isObject(d)) throw new Error(`${where} must be an object.`)
    onlyKeys(d, ['id', 'fields', 'heroPhoto'], where)
    const did = id(d.id, where)
    if (seen.has('d:' + did)) throw new Error(`${where}: "${did}" appears twice.`)
    seen.add('d:' + did)
    const fields: PackDestination['fields'] = {}
    if (d.fields !== undefined) {
      if (!isObject(d.fields)) throw new Error(`${where}.fields must be an object.`)
      for (const [k, v] of Object.entries(d.fields)) {
        if (!(DESTINATION_FIELDS as readonly string[]).includes(k)) throw new Error(`${where}.fields: "${k}" can't be imported.`)
        if (typeof v !== 'string') throw new Error(`${where}.fields.${k} must be text.`)
        fields[k as DestinationField] = v
      }
    }
    return { id: did, fields, heroPhoto: d.heroPhoto === undefined || d.heroPhoto === null ? null : photo(d.heroPhoto, `${where}.heroPhoto`) }
  })

  const places = ((raw.places ?? []) as unknown[]).map((p, i): PackPlace => {
    const where = `places[${i}]`
    if (!isObject(p)) throw new Error(`${where} must be an object.`)
    onlyKeys(p, ['id', 'destinationId', 'fields', 'addPhotos', 'markNoFreeSource'], where)
    const pid = id(p.id, where)
    if (seen.has('p:' + pid)) throw new Error(`${where}: "${pid}" appears twice.`)
    seen.add('p:' + pid)
    if (p.destinationId !== undefined && (typeof p.destinationId !== 'string' || !ID.test(p.destinationId))) {
      throw new Error(`${where}.destinationId must be a destination id.`)
    }
    const fields: PackPlace['fields'] = {}
    if (p.fields !== undefined) {
      if (!isObject(p.fields)) throw new Error(`${where}.fields must be an object.`)
      for (const [k, v] of Object.entries(p.fields)) {
        if (k === 'tags' || k === 'nearby') {
          if (!isTextList(v)) throw new Error(`${where}.fields.${k} must be a list of text.`)
          fields[k] = v
        } else if ((TEXT_FIELDS as readonly string[]).includes(k)) {
          if (typeof v !== 'string') throw new Error(`${where}.fields.${k} must be text.`)
          fields[k as TextField] = v
        } else {
          throw new Error(`${where}.fields: "${k}" can't be imported.`)
        }
      }
    }
    const addPhotos = p.addPhotos ?? []
    if (!Array.isArray(addPhotos)) throw new Error(`${where}.addPhotos must be a list.`)
    const marks = (p.markNoFreeSource ?? []) as unknown
    if (!Array.isArray(marks) || marks.some((g) => !GAPS.includes(g as GapKind))) {
      throw new Error(`${where}.markNoFreeSource may only hold "PHOTOS" and "HISTORY".`)
    }
    return {
      id: pid, destinationId: (p.destinationId as string | undefined) ?? null, fields,
      addPhotos: addPhotos.map((x, j) => photo(x, `${where}.addPhotos[${j}]`)),
      markNoFreeSource: marks as GapKind[],
    }
  })
  return { destinations, places }
}

/** What a new place needs before it can be created, or null when it can be. */
export function cannotCreatePlace(entry: PackPlace, destinationKnown: boolean): string | null {
  if (!entry.destinationId) return 'New place: needs a "destinationId".'
  if (!destinationKnown) return `New place: destination "${entry.destinationId}" doesn't exist and isn't in this pack.`
  if (!entry.fields.name?.trim() || !entry.fields.circuit?.trim()) return 'New place: needs "name" and "circuit".'
  return null
}

export function cannotCreateDestination(entry: PackDestination): string | null {
  return entry.fields.name?.trim() && entry.fields.country?.trim() ? null : 'New destination: needs "name" and "country".'
}

/** Whether the pack moves this existing place to another destination. */
export function isMove(place: Place | undefined, entry: PackPlace): boolean {
  return !!place && !!entry.destinationId && entry.destinationId !== place.destinationId
}

/**
 * The place as an edit form would send it, with the pack's fields applied. Nearby is set in a second pass; a place
 * that moves drops its old nearby links in the first (they belong to the destination it leaves).
 */
export function placeInput(place: Place | undefined, entry: PackPlace, withNearby: boolean): PlaceInput {
  const { nearby, ...fields } = entry.fields
  const moving = isMove(place, entry)
  const base: PlaceInput = {
    name: place?.name ?? '', area: place?.area ?? '', circuit: place?.circuit ?? '', tags: place?.tags ?? [],
    crowd: place?.crowd ?? '', duration: place?.duration ?? '', overview: place?.overview ?? '', whyFamous: place?.whyFamous ?? '',
    bestTime: place?.bestTime ?? '', history: place?.history ?? '', historySourceUrl: place?.historySourceUrl ?? '',
    notes: place?.notes ?? '', mapQuery: place?.mapQuery ?? '', officialUrl: place?.officialUrl ?? '',
    nearby: place?.nearby ?? [], hidden: !!place?.hidden,
  }
  return {
    ...base, ...fields,
    nearby: withNearby && nearby ? nearby : moving ? [] : base.nearby,
    ...(place ? { expectedUpdatedAt: place.updatedAt, ...(moving ? { destinationId: entry.destinationId! } : {}) }
      : { id: entry.id, destinationId: entry.destinationId ?? '' }),
  }
}

export function destinationInput(d: Destination | undefined, entry: PackDestination): DestinationInput {
  return {
    name: d?.name ?? '', country: d?.country ?? '', state: d?.state ?? '', district: d?.district ?? '', tagline: d?.tagline ?? '', summary: d?.summary ?? '',
    bestTime: d?.bestTime ?? '', historySourceUrl: d?.historySourceUrl ?? '',
    ...entry.fields,
    ...(d ? { expectedUpdatedAt: d.updatedAt } : { id: entry.id }),
  }
}

/** Fields whose value the pack changes: [field, before, after]. For a new entry every listed field counts. */
export function fieldChanges(current: object | undefined, fields: Record<string, unknown>): [string, string, string][] {
  const out: [string, string, string][] = []
  const show = (v: unknown) => (Array.isArray(v) ? v.join(', ') : v === null || v === undefined ? '' : String(v))
  for (const [k, v] of Object.entries(fields)) {
    const b = show((current as Record<string, unknown> | undefined)?.[k])
    const a = show(v)
    if (a !== b) out.push([k, b, a])
  }
  return out
}

const fileName = (url: string) => decodeURIComponent(url.split(/File:/)[1] ?? url).replace(/_/g, ' ')

/** Photos the pack adds that the place doesn't have yet. */
export function newPhotos(place: Place | undefined, entry: PackPlace) {
  const have = new Set((place?.photos ?? []).map((p) => fileName(p.sourceUrl)))
  return entry.addPhotos.filter((p) => !have.has(fileName(p.sourceUrl)))
}

export function sameFile(a: string, b: string) {
  return fileName(a) === fileName(b)
}
