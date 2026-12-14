import { useEffect, useState } from 'react'
import { Link, NavLink, Outlet } from 'react-router-dom'

const THEME_KEY = 'roamplan.theme'

function ThemeToggle() {
  const [dark, setDark] = useState(() => document.documentElement.dataset.theme === 'dark')
  useEffect(() => {
    document.documentElement.dataset.theme = dark ? 'dark' : 'light'
    document.querySelector('meta[name="theme-color"]')?.setAttribute('content', dark ? '#101712' : '#f4f5ef')
    try { localStorage.setItem(THEME_KEY, dark ? 'dark' : 'light') } catch { /* private mode */ }
  }, [dark])
  return (
    <button className="btn ghost" onClick={() => setDark(!dark)} aria-pressed={dark}
      aria-label={dark ? 'Switch to light theme' : 'Switch to dark theme'}>
      {dark ? '☀ Light' : '☾ Dark'}
    </button>
  )
}

export default function Layout() {
  return (
    <>
      <header className="topbar">
        <Link to="/" className="brand" aria-label="RoamPlan home">
          <span className="brand-icon" aria-hidden>⌖</span>
          <span><b>RoamPlan</b><small>EXPLORE · PLAN · GO</small></span>
        </Link>
        <nav className="nav">
          <NavLink to="/" end>Destinations</NavLink>
          <NavLink to="/trips">My trips</NavLink>
          <ThemeToggle />
        </nav>
      </header>
      <main className="page">
        <Outlet />
      </main>
      <footer className="footer">
        Photos from Wikimedia Commons and history excerpts from Wikipedia are shown with their authors and licences.
        Guidance is editorial — check opening hours, access and weather locally before you travel.
        {' '}<Link to="/admin" className="footer-admin">Admin</Link>
      </footer>
    </>
  )
}
