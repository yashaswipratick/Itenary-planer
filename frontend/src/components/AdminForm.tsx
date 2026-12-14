import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { storedToken } from '../lib/auth'

/** Admin screens need a sign-in; without one, point to the Admin page instead of failing on the first request. */
export function AdminGate({ children }: { children: ReactNode }) {
  if (!storedToken()) {
    return (
      <div className="panel admin">
        <h1>Admin</h1>
        <p className="muted">Your admin sign-in has expired or you are not signed in.</p>
        <Link className="btn primary" to="/admin">Sign in</Link>
      </div>
    )
  }
  return <>{children}</>
}

interface FieldProps {
  label: string
  value: string
  onChange: (value: string) => void
  max: number
  rows?: number
  required?: boolean
  wide?: boolean
  hint?: string
  placeholder?: string
  disabled?: boolean
  type?: 'text' | 'url'
}

/** One labelled input or textarea, with an optional hint underneath. */
export function Field({ label, value, onChange, max, rows, required, wide, hint, placeholder, disabled, type = 'text' }: FieldProps) {
  const common = {
    value, maxLength: max, required, placeholder, disabled,
    onChange: (e: { target: { value: string } }) => onChange(e.target.value),
  }
  return (
    <label className={wide || rows ? 'wide' : undefined}>
      <span>{label}{required && <span className="req" aria-hidden> *</span>}</span>
      {rows ? <textarea rows={rows} {...common} /> : <input type={type} {...common} />}
      {hint && <small className="muted">{hint}</small>}
    </label>
  )
}
