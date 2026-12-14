import type {
  Destination, Itinerary, ItineraryInput, ItineraryListItem, PlaceDetail, PlaceSummary, PlanRequest, PlanResponse,
} from './types'

const BASE = (import.meta.env.VITE_API_BASE ?? '').replace(/\/$/, '')
const CLIENT_KEY = 'roamplan.clientId'

/** Anonymous per-browser id that "owns" saved itineraries until real accounts exist. */
export function clientId(): string {
  let id = localStorage.getItem(CLIENT_KEY)
  if (!id) {
    id = crypto.randomUUID()
    localStorage.setItem(CLIENT_KEY, id)
  }
  return id
}

export class ApiError extends Error {
  status: number
  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  let res: Response
  try {
    res = await fetch(BASE + path, {
      ...init,
      headers: { 'Content-Type': 'application/json', 'X-Client-Id': clientId(), ...init.headers },
    })
  } catch {
    throw new ApiError(0, 'Cannot reach the RoamPlan API. Is the backend running?')
  }
  if (!res.ok) {
    let detail = res.statusText
    try {
      const body = await res.json()
      detail = body.detail || body.message || detail
    } catch { /* not JSON */ }
    throw new ApiError(res.status, detail || `Request failed (${res.status})`)
  }
  return res.status === 204 ? (undefined as T) : res.json()
}

/** The signed-in admin, as the API sees them. */
export interface AdminProfile { email: string; name?: string; picture?: string }

export const api = {
  adminMe: (idToken: string) => request<AdminProfile>('/api/admin/me', { headers: { Authorization: `Bearer ${idToken}` } }),
  destinations: () => request<Destination[]>('/api/destinations'),
  destination: (id: string) => request<Destination>(`/api/destinations/${encodeURIComponent(id)}`),
  places: (destinationId: string) => request<PlaceSummary[]>(`/api/destinations/${encodeURIComponent(destinationId)}/places`),
  place: (id: string) => request<PlaceDetail>(`/api/places/${encodeURIComponent(id)}`),
  plan: (body: PlanRequest) => request<PlanResponse>('/api/itineraries/plan', { method: 'POST', body: JSON.stringify(body) }),
  myItineraries: () => request<ItineraryListItem[]>('/api/itineraries'),
  itinerary: (id: string) => request<Itinerary>(`/api/itineraries/${encodeURIComponent(id)}`),
  createItinerary: (body: ItineraryInput) => request<Itinerary>('/api/itineraries', { method: 'POST', body: JSON.stringify(body) }),
  updateItinerary: (id: string, body: ItineraryInput) =>
    request<Itinerary>(`/api/itineraries/${encodeURIComponent(id)}`, { method: 'PUT', body: JSON.stringify(body) }),
  deleteItinerary: (id: string) => request<void>(`/api/itineraries/${encodeURIComponent(id)}`, { method: 'DELETE' }),
}

export function mapsSearchUrl(query: string): string {
  return 'https://www.google.com/maps/search/?api=1&query=' + encodeURIComponent(query)
}

/** Google Maps directions through up to 10 stops (no API key needed). */
export function mapsRouteUrl(queries: string[]): string | null {
  const q = queries.filter(Boolean).slice(0, 10)
  if (q.length === 0) return null
  if (q.length === 1) return mapsSearchUrl(q[0])
  const params = new URLSearchParams({ api: '1', origin: q[0], destination: q[q.length - 1], travelmode: 'driving' })
  if (q.length > 2) params.set('waypoints', q.slice(1, -1).join('|'))
  return 'https://www.google.com/maps/dir/?' + params.toString()
}
