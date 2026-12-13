/// <reference types="vitest/config" />
import path from 'node:path'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// The SPA talks to the API on the same origin; in development Vite proxies /api to Spring Boot.
const apiTarget = process.env.VITE_API_PROXY_TARGET ?? 'http://localhost:8080'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': path.resolve(import.meta.dirname, 'src') },
  },
  build: {
    // The real gate is the gzip budget in scripts/check-bundle-size.mjs (npm run size, run in CI).
    // The raw-size warning only fires for the framework entry chunk, which that budget covers.
    chunkSizeWarningLimit: 600,
  },
  server: {
    port: 5173,
    proxy: {
      '/api': { target: apiTarget, changeOrigin: false },
    },
  },
  test: {
    environment: 'jsdom',
    globals: false,
    setupFiles: ['./src/test/setup.ts'],
    css: false,
    // UI tests drive real timers (e.g. the 1.5 s discovery poll); leave headroom under parallel load.
    testTimeout: 15_000,
  },
})
