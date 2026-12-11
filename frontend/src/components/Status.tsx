export function Loading({ label = 'Loading…' }: { label?: string }) {
  return <div className="status" role="status"><span className="spinner" aria-hidden /> {label}</div>
}

export function ErrorBox({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div className="status error" role="alert">
      <span>{message}</span>
      {onRetry && <button className="btn" onClick={onRetry}>Try again</button>}
    </div>
  )
}
