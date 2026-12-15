import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import ContentGaps from '../components/AdminGaps'
import { ChangeFeed } from '../components/AdminHistory'
import { ErrorBox, Loading } from '../components/Status'
import { adminApi, api, ApiError, type AdminProfile } from '../lib/api'
import { useAsync } from '../lib/hooks'
import { ADMIN_SIGN_IN_CONFIGURED, GOOGLE_CLIENT_ID, loadGoogle, readProfile, signOut, storedToken, storeToken } from '../lib/auth'
import { useDocumentTitle } from '../lib/hooks'

type State =
  | { kind: 'signed-out' }
  | { kind: 'checking' }
  | { kind: 'admin'; profile: AdminProfile }
  | { kind: 'not-admin'; email: string }
  | { kind: 'error'; message: string }

export default function AdminPage() {
  useDocumentTitle('Admin')
  const [state, setState] = useState<State>(() => storedToken() ? { kind: 'checking' } : { kind: 'signed-out' })
  const buttonRef = useRef<HTMLDivElement>(null)

  /** Asks the API who this token belongs to. The caller has already shown "checking". */
  const verify = useCallback(async (token: string) => {
    try {
      setState({ kind: 'admin', profile: await api.adminMe(token) })
      storeToken(token)
    } catch (e) {
      signOut()
      if (e instanceof ApiError && e.status === 403) {
        setState({ kind: 'not-admin', email: readProfile(token)?.email ?? 'This account' })
      } else if (e instanceof ApiError && e.status === 404) {
        setState({ kind: 'error', message: 'The API does not support admin sign-in yet. It is probably running an older version: restart or redeploy it.' })
      } else if (e instanceof ApiError && e.status === 401) {
        setState({ kind: 'error', message: 'Google sign-in could not be verified. Please sign in again.' })
      } else {
        setState({ kind: 'error', message: e instanceof Error ? e.message : 'Sign-in failed' })
      }
    }
  }, [])

  // Re-check a token kept from earlier in this tab (initial state is already "checking").
  useEffect(() => {
    const token = storedToken()
    // oxlint-disable-next-line react/set-state-in-effect -- verify sets state only after the API call resolves
    if (token) void verify(token)
  }, [verify])

  // Show Google's button whenever signed out.
  const signedOut = state.kind !== 'admin' && state.kind !== 'checking'
  useEffect(() => {
    if (!signedOut || !ADMIN_SIGN_IN_CONFIGURED) return
    let cancelled = false
    loadGoogle().then(google => {
      if (cancelled || !buttonRef.current) return
      google.initialize({
        client_id: GOOGLE_CLIENT_ID,
        callback: ({ credential }) => { setState({ kind: 'checking' }); void verify(credential) },
        cancel_on_tap_outside: true,
        use_fedcm_for_button: true,
      })
      buttonRef.current.replaceChildren()
      google.renderButton(buttonRef.current, { type: 'standard', theme: 'outline', size: 'large', text: 'signin_with', shape: 'pill' })
    }).catch(e => !cancelled && setState({ kind: 'error', message: e.message }))
    return () => { cancelled = true }
  }, [signedOut, verify])

  const leave = () => { signOut(); setState({ kind: 'signed-out' }) }

  if (!ADMIN_SIGN_IN_CONFIGURED) {
    return (
      <div className="panel admin">
        <h1>Admin</h1>
        <p className="muted">Admin sign-in is not configured for this site (missing sign-in settings).</p>
      </div>
    )
  }

  return (
    <div className="panel admin">
      <h1>Admin</h1>
      {state.kind === 'checking' && <Loading label="Checking your sign-in…" />}

      {state.kind === 'admin' && (
        <>
          <div className="admin-who">
            {state.profile.picture && <img src={state.profile.picture} alt="" width={40} height={40} referrerPolicy="no-referrer" />}
            <div>
              <b>{state.profile.name || state.profile.email}</b>
              <div className="muted">{state.profile.email} · admin</div>
            </div>
          </div>
          <button className="btn small ghost" onClick={leave}>Sign out</button>
          <AdminDestinations />
          <section className="admin-section">
            <div className="admin-head"><h2>Content gaps</h2><Link className="btn" to="/admin/import">Import content</Link></div>
            <ContentGaps />
          </section>
          <section className="admin-section">
            <div className="admin-head"><h2>Recent changes</h2></div>
            <ChangeFeed load={adminApi.recentChanges} showEntity />
          </section>
        </>
      )}

      {state.kind === 'not-admin' && (
        <p className="status error" role="alert">
          {state.email} is not an admin of this site. Sign in with an admin Google account, or <Link to="/">go back to destinations</Link>.
        </p>
      )}
      {state.kind === 'error' && <ErrorBox message={state.message} />}

      {signedOut && (
        <>
          <p className="muted">Sign in with an admin Google account to manage the catalogue.</p>
          <div ref={buttonRef} className="google-button" />
        </>
      )}
    </div>
  )
}

function AdminDestinations() {
  const list = useAsync(() => api.destinations(), [])
  return (
    <section className="admin-section">
      <div className="admin-head">
        <h2>Destinations</h2>
        <Link className="btn primary small" to="/admin/destinations/new">+ New destination</Link>
      </div>
      {list.error && <ErrorBox message={list.error} onRetry={list.reload} />}
      {list.loading && <Loading />}
      <ul className="admin-list">
        {list.data?.map((d) => (
          <li key={d.id}>
            <Link to={`/admin/destinations/${d.id}`}><b>{d.name}</b></Link>
            <span className="muted"> · {d.state ? `${d.state}, ` : ''}{d.country}</span>
          </li>
        ))}
      </ul>
    </section>
  )
}
