/**
 * Google sign-in for the admin area, using Google Identity Services (GIS).
 * Google returns a signed ID token (a JWT); the API verifies it and checks the admin allow-list.
 * The token is kept in localStorage (shared by this site's tabs) until it expires (about 1 hour) or you sign out.
 * No passwords, no cookies.
 */

export const GOOGLE_CLIENT_ID = (import.meta.env.VITE_GOOGLE_CLIENT_ID ?? '').trim()
/** URL of Google's sign-in script, from configuration like the client id. */
const GSI_SRC = (import.meta.env.VITE_GOOGLE_GSI_CLIENT_URL ?? '').trim()

/** Admin sign-in is shown only when both settings are present. */
export const ADMIN_SIGN_IN_CONFIGURED = GOOGLE_CLIENT_ID !== '' && GSI_SRC !== ''

const TOKEN_KEY = 'roamplan.adminIdToken'

interface CredentialResponse { credential: string }
interface GoogleId {
  initialize(config: {
    client_id: string
    callback: (response: CredentialResponse) => void
    auto_select?: boolean
    cancel_on_tap_outside?: boolean
    use_fedcm_for_button?: boolean
  }): void
  renderButton(parent: HTMLElement, options: Record<string, string | number>): void
  disableAutoSelect(): void
}
declare global {
  interface Window { google?: { accounts: { id: GoogleId } } }
}

/** Display-only view of the token's claims. Never trusted for access: the API verifies the signature. */
export interface TokenProfile { email: string; name?: string; picture?: string; exp: number }

export function readProfile(token: string): TokenProfile | null {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    const json = decodeURIComponent(Array.from(atob(payload), c => '%' + c.charCodeAt(0).toString(16).padStart(2, '0')).join(''))
    const claims = JSON.parse(json)
    return typeof claims.email === 'string' && typeof claims.exp === 'number' ? claims : null
  } catch {
    return null
  }
}

/** The stored token if it is still valid for at least another minute. */
export function storedToken(): string | null {
  try {
    const token = localStorage.getItem(TOKEN_KEY)
    const profile = token ? readProfile(token) : null
    if (token && profile && profile.exp * 1000 > Date.now() + 60_000) return token
    localStorage.removeItem(TOKEN_KEY)
  } catch { /* storage disabled */ }
  return null
}

export function storeToken(token: string) {
  try { localStorage.setItem(TOKEN_KEY, token) } catch { /* storage disabled: works for this page view */ }
}

export function signOut() {
  try { localStorage.removeItem(TOKEN_KEY) } catch { /* ignore */ }
  window.google?.accounts.id.disableAutoSelect()
}

let loading: Promise<GoogleId> | null = null

/** Loads Google's sign-in script once, only when the admin page needs it. */
export function loadGoogle(): Promise<GoogleId> {
  if (window.google?.accounts?.id) return Promise.resolve(window.google.accounts.id)
  loading ??= new Promise<GoogleId>((resolve, reject) => {
    const script = document.createElement('script')
    script.src = GSI_SRC
    script.async = true
    script.onload = () => window.google?.accounts?.id ? resolve(window.google.accounts.id) : reject(new Error('Google sign-in did not load'))
    script.onerror = () => { loading = null; reject(new Error('Could not load Google sign-in. Check your connection or ad blocker.')) }
    document.head.appendChild(script)
  })
  return loading
}
