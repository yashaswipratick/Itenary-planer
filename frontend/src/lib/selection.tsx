import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'

/**
 * The traveller's shortlist of places, per destination, kept in localStorage
 * so it survives reloads while they browse.
 */
type Selection = Record<string, string[]> // destinationId -> placeIds in pick order

interface SelectionApi {
  selected: (destinationId: string) => string[]
  has: (destinationId: string, placeId: string) => boolean
  toggle: (destinationId: string, placeId: string) => void
  set: (destinationId: string, placeIds: string[]) => void
  clear: (destinationId: string) => void
}

const KEY = 'roamplan.selection'
const Ctx = createContext<SelectionApi | null>(null)

function read(): Selection {
  try {
    return JSON.parse(localStorage.getItem(KEY) || '{}')
  } catch {
    return {}
  }
}

export function SelectionProvider({ children }: { children: ReactNode }) {
  const [sel, setSel] = useState<Selection>(read)
  useEffect(() => {
    localStorage.setItem(KEY, JSON.stringify(sel))
  }, [sel])

  const set = useCallback((d: string, ids: string[]) => setSel((s) => ({ ...s, [d]: ids })), [])
  const api = useMemo<SelectionApi>(() => ({
    selected: (d) => sel[d] ?? [],
    has: (d, p) => (sel[d] ?? []).includes(p),
    toggle: (d, p) => setSel((s) => {
      const cur = s[d] ?? []
      return { ...s, [d]: cur.includes(p) ? cur.filter((x) => x !== p) : [...cur, p] }
    }),
    set,
    clear: (d) => set(d, []),
  }), [sel, set])

  return <Ctx.Provider value={api}>{children}</Ctx.Provider>
}

// eslint-disable-next-line react-refresh/only-export-components
export function useSelection(): SelectionApi {
  const v = useContext(Ctx)
  if (!v) throw new Error('useSelection outside SelectionProvider')
  return v
}
