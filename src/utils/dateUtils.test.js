import { describe, expect, it } from 'vitest'
import { addDays, formatDate, parseIsoDate, toIsoDate } from './dateUtils'

describe('toIsoDate', () => {
  it('formats the local date as YYYY-MM-DD with zero padding', () => {
    expect(toIsoDate(new Date(2026, 0, 5))).toBe('2026-01-05')
  })

  it('uses the local date late in the evening', () => {
    expect(toIsoDate(new Date(2026, 11, 31, 23, 59))).toBe('2026-12-31')
  })
})

describe('parseIsoDate', () => {
  it('parses a backend date as local midnight', () => {
    expect(parseIsoDate('2026-03-01')).toEqual(new Date(2026, 2, 1))
  })
})

describe('addDays', () => {
  it('moves across month and year boundaries', () => {
    expect(toIsoDate(addDays(new Date(2026, 11, 30), 3))).toBe('2027-01-02')
    expect(toIsoDate(addDays(new Date(2026, 2, 1), -1))).toBe('2026-02-28')
  })
})

describe('formatDate', () => {
  it('formats a backend date as MM/DD/YYYY', () => {
    expect(formatDate('2026-08-01')).toBe('08/01/2026')
  })
})
