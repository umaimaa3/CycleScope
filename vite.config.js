import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  test: {
    // Frontend tests run in a simulated browser (docs/TESTING.md Section 2)
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.js'],
    include: ['src/**/*.test.{js,jsx}'],
    // More workers are not faster, and slow the page down enough to fail tests
    maxWorkers: '50%',
    testTimeout: 15000,
  },
})
