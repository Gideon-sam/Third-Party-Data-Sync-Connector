import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react()],
  server: {
    // Calls to /api go to our Spring Boot backend
    proxy: { '/api': 'http://localhost:8081' },
  },
})
