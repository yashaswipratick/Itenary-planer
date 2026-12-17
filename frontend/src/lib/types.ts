export interface Photo {
  url: string
  caption: string
  credit: string
  license: string
  sourceUrl: string
}

export interface Destination {
  id: string
  name: string
  country: string
  state: string
  district?: string
  tagline: string
  summary: string
  bestTime: string
  historySourceUrl: string | null
  heroPhoto: Photo | null
  updatedAt?: string | null
}

export interface PlaceSummary {
  destinationId: string
  circuit: string
  name: string
  id: string
  area: string
  tags: string[]
  crowd: string
  duration: string
  overview: string
  bestTime: string
  photoCount: number | null
  coverPhoto: Photo | null
  hidden?: boolean | null
}

export interface Place {
  id: string
  destinationId: string
  name: string
  area: string
  circuit: string
  tags: string[]
  crowd: string
  duration: string
  overview: string
  whyFamous: string
  bestTime: string
  history: string | null
  historySourceUrl: string | null
  notes: string
  mapQuery: string
  officialUrl: string | null
  nearby: string[]
  photos: Photo[]
  hidden?: boolean | null
  updatedAt?: string | null
}

/** Admin: create (id required) or edit a destination. */
export interface DestinationInput {
  id?: string
  name: string
  country: string
  state: string
  district?: string
  tagline: string
  summary: string
  bestTime: string
  historySourceUrl: string
  expectedUpdatedAt?: string | null
}

/** Admin: create (id and destinationId required) or edit a place. Photos are managed separately. */
export interface PlaceInput {
  id?: string
  destinationId?: string
  name: string
  area: string
  circuit: string
  tags: string[]
  crowd: string
  duration: string
  overview: string
  whyFamous: string
  bestTime: string
  history: string
  historySourceUrl: string
  notes: string
  mapQuery: string
  officialUrl: string
  nearby: string[]
  hidden: boolean
  expectedUpdatedAt?: string | null
}

export interface PlaceDetail {
  place: Place
  nearby: { id: string; name: string }[]
}

export interface Stop {
  placeId: string | null
  name: string
  startTime: string | null
  durationMinutes: number | null
  notes: string | null
  mapQuery: string | null
  visited: boolean
}

export interface Day {
  dayNumber: number
  title: string | null
  stops: Stop[]
}

export interface ItineraryInput {
  title: string
  destinationId: string
  startDate: string | null
  travellers: number | null
  notes: string | null
  days: Day[]
}

export interface Itinerary extends ItineraryInput {
  id: string
  createdAt: string
  updatedAt: string
  editable: boolean
}

export interface ItineraryListItem {
  id: string
  title: string
  destinationId: string
  startDate: string | null
  dayCount: number
  stopCount: number
  updatedAt: string
}

export interface PlanRequest {
  destinationId: string
  placeIds: string[]
  dayCount: number
  dayStart: string
  dayEnd: string
  includeLunch: boolean
}

export interface PlanResponse {
  days: Day[]
  warnings: string[]
}

/** A candidate photo from "Find photos", and where it was found. */
export interface PhotoSuggestion {
  photo: Photo
  foundIn: string
}

/** One admin edit: who, when, what kind, and each changed field before and after (null = empty). */
export interface Change {
  id: string
  at: string
  entityType: 'destination' | 'place'
  entityId: string
  entityName: string | null
  destinationId: string | null
  action: 'CREATED' | 'EDITED' | 'HIDDEN' | 'SHOWN' | 'PHOTOS' | 'HERO_PHOTO' | 'GAPS' | 'MOVED'
  editor: string
  changes: { field: string; before: string | null; after: string | null }[]
}

export type GapKind = 'PHOTOS' | 'HISTORY'

/** A destination or place with missing content; accepted = gaps marked "no free source". */
export interface ContentGapItem {
  entityType: 'destination' | 'place'
  id: string
  name: string
  destinationId: string
  destinationName: string | null
  hidden: boolean
  missing: { gap: GapKind; detail: string }[]
  accepted: GapKind[]
}
