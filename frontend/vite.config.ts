import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// In development the API runs on :8080; requests to /api are proxied so no CORS setup is needed.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: { '/api': 'http://localhost:8080' },
  },
})
