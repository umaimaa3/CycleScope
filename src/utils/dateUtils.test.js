import { describe, expect, it } from 'vitest'
import { toIsoDate } from './dateUtils'

describe('toIsoDate', () => {
  it('formats the local date as YYYY-MM-DD with zero padding', () => {
    expect(toIsoDate(new Date(2026, 0, 5))).toBe('2026-01-05')
  })

  it('uses the local date late in the evening', () => {
    expect(toIsoDate(new Date(2026, 11, 31, 23, 59))).toBe('2026-12-31')
  })
})
