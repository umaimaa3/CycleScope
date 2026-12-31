// Adds DOM matchers such as toBeInTheDocument() to Vitest's expect,
// and unmounts rendered components after each test
import '@testing-library/jest-dom/vitest'
import { cleanup, configure } from '@testing-library/react'
import { afterEach } from 'vitest'

// The default of 1 second is too short when the computer is busy
configure({ asyncUtilTimeout: 5000 })

afterEach(() => {
  cleanup()
})
