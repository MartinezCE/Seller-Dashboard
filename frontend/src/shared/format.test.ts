import { describe, expect, it } from 'vitest'
import { formatArsShort, formatRelativeAge, formatRelativeDate, formatRelativeMinutes } from './format'

describe('formatArsShort', () => {
  it('formats millions without trailing zero decimals', () => {
    expect(formatArsShort(6_000_000)).toBe('$6M')
  })

  it('formats millions with one decimal when not round', () => {
    expect(formatArsShort(4_500_000)).toBe('$4,5M')
  })

  it('formats thousands as "mil"', () => {
    expect(formatArsShort(800_000)).toBe('$800 mil')
  })

  it('formats thousands with one decimal when not round', () => {
    expect(formatArsShort(1_500)).toBe('$1,5 mil')
  })

  it('formats values under a thousand as a plain rounded amount', () => {
    expect(formatArsShort(500)).toBe('$500')
  })

  it('formats zero', () => {
    expect(formatArsShort(0)).toBe('$0')
  })

  it('formats negative amounts with a leading sign', () => {
    expect(formatArsShort(-2_000_000)).toBe('-$2M')
  })
})

describe('formatRelativeMinutes', () => {
  const now = new Date('2026-12-12T10:10:00Z').getTime()

  it('shows "justo ahora" for less than a minute', () => {
    expect(formatRelativeMinutes('2026-12-12T10:09:40Z', now)).toBe('Actualizado justo ahora')
  })

  it('shows minutes for less than an hour', () => {
    expect(formatRelativeMinutes('2026-12-12T10:05:00Z', now)).toBe('Actualizado hace 5 min')
  })

  it('shows hours when 60 minutes or more have elapsed', () => {
    expect(formatRelativeMinutes('2026-12-12T08:10:00Z', now)).toBe('Actualizado hace 2 h')
  })

  it('never shows a negative elapsed time for clock skew', () => {
    expect(formatRelativeMinutes('2026-12-12T10:11:00Z', now)).toBe('Actualizado justo ahora')
  })
})

describe('formatRelativeDate', () => {
  // 2026-12-12T10:10:00Z is 2026-12-12 07:10 in America/Argentina/Buenos_Aires (UTC-3).
  const now = new Date('2026-12-12T10:10:00Z').getTime()

  it('shows "Hoy HH:mm" for a timestamp on the same Argentina calendar day', () => {
    expect(formatRelativeDate('2026-12-12T13:22:00Z', now)).toBe('Hoy 10:22')
  })

  it('shows "Hoy HH:mm" even just after local midnight', () => {
    expect(formatRelativeDate('2026-12-12T03:05:00Z', now)).toBe('Hoy 00:05')
  })

  it('shows "Ayer HH:mm" for the previous Argentina calendar day', () => {
    expect(formatRelativeDate('2026-12-12T00:05:00Z', now)).toBe('Ayer 21:05')
  })

  it('shows a short dd/mm HH:mm date for anything older than yesterday', () => {
    expect(formatRelativeDate('2026-12-01T13:00:00Z', now)).toBe('01/12 10:00')
  })

  it('never shows a year', () => {
    expect(formatRelativeDate('2025-01-15T13:00:00Z', now)).not.toContain('2025')
  })
})

describe('formatRelativeAge', () => {
  const now = new Date('2026-12-12T10:00:00Z').getTime()

  it('shows hours under a day, not stale', () => {
    expect(formatRelativeAge('2026-12-12T07:00:00Z', now)).toEqual({ text: 'hace 3 h', isStale: false })
  })

  it('shows days from 24h onward, not stale when under the threshold', () => {
    expect(formatRelativeAge('2026-12-10T10:00:00Z', now)).toEqual({ text: 'hace 2 d', isStale: false })
  })

  it('flags as stale once the age reaches 7 days', () => {
    expect(formatRelativeAge('2026-12-05T10:00:00Z', now)).toEqual({ text: 'hace 7 d', isStale: true })
  })

  it('flags as stale well beyond the threshold', () => {
    expect(formatRelativeAge('2026-11-13T10:00:00Z', now)).toEqual({ text: 'hace 29 d', isStale: true })
  })

  it('never shows a negative age for clock skew', () => {
    expect(formatRelativeAge('2026-12-12T10:05:00Z', now)).toEqual({ text: 'hace 0 h', isStale: false })
  })
})
