import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// AC-FND-03 / D-1: the four brief-verbatim prefixes are proxied to the backend. The target defaults
// to :8080 and is overridable via VITE_BACKEND_URL, so `./start.ps1` can move the API to 8081 when
// Apache httpd already owns 8080 (see README "Port note").
const backendUrl = process.env.VITE_BACKEND_URL ?? 'http://localhost:8080'

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/appointments': backendUrl,
      '/providers': backendUrl,
      '/slots': backendUrl,
      '/suggestions': backendUrl,
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/setupTests.ts',
  },
})
