import { readFileSync } from 'node:fs'
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

const certificate = process.env.ENSER_DEV_TLS_CERT
const privateKey = process.env.ENSER_DEV_TLS_KEY
if (Boolean(certificate) !== Boolean(privateKey)) {
  throw new Error('Set both ENSER_DEV_TLS_CERT and ENSER_DEV_TLS_KEY for local HTTPS')
}

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    react(),
    tailwindcss(),
  ],
  server: {
    port: 5173,
    https: certificate && privateKey
      ? { cert: readFileSync(certificate), key: readFileSync(privateKey) }
      : undefined,
    proxy: {
      '/api': {
        target: 'http://localhost:18080',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api/, ''),
      },
      '/images': {
        target: 'http://localhost:18080',
        changeOrigin: true,
      },
    },
  },
})
