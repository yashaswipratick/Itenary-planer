import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// In development the API runs on :8080; requests to /api are proxied so no CORS setup is needed.
// VITE_BASE_PATH is the sub-path the app is served from (e.g. /Itenary-planer/ on GitHub Pages).
export default defineConfig({
  base: process.env.VITE_BASE_PATH || '/',
  plugins: [react()],
  server: {
    port: 5173,
    proxy: { '/api': 'http://localhost:8080' },
  },
})
