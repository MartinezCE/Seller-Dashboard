/**
 * Shared money/date formatting (ARS currency, America/Argentina/Buenos_Aires
 * timezone), per the product's locale requirements. Centralized here so no
 * feature re-implements `Intl` formatting by hand.
 */
const CURRENCY_FORMATTER = new Intl.NumberFormat('es-AR', {
  style: 'currency',
  currency: 'ARS',
  maximumFractionDigits: 2,
})

const DATE_TIME_FORMATTER = new Intl.DateTimeFormat('es-AR', {
  timeZone: 'America/Argentina/Buenos_Aires',
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

// `hourCycle: 'h23'` is forced explicitly: the `es-AR` locale data in some
// ICU builds (e.g. Node's bundled "full-icu") still defaults to a 12-hour
// clock with an "a. m./p. m." suffix, which this UI never wants.
const TIME_ONLY_FORMATTER = new Intl.DateTimeFormat('es-AR', {
  timeZone: 'America/Argentina/Buenos_Aires',
  hourCycle: 'h23',
  hour: '2-digit',
  minute: '2-digit',
})

// Built from individual zero-padded parts (see `formatRelativeDate`) rather
// than one combined `Intl.DateTimeFormat`, since the locale's "day/month"
// grouping isn't guaranteed to zero-pad or to separate with a plain space.
const SHORT_DATE_PART_FORMATTER = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'America/Argentina/Buenos_Aires',
  day: '2-digit',
  month: '2-digit',
})

const DAY_KEY_FORMATTER = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'America/Argentina/Buenos_Aires',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
})

export function formatArs(amount: number): string {
  return CURRENCY_FORMATTER.format(amount)
}

/**
 * Short ARS format for tight spaces (chart axes), e.g. "$6M", "$4,5M",
 * "$800 mil", "$500". Only one decimal, and only when it's not a trailing
 * zero (so "$4M" instead of "$4,0M"). Does not replace `formatArs`, which is
 * still the full currency format used everywhere else.
 */
export function formatArsShort(amount: number): string {
  const abs = Math.abs(amount)
  const sign = amount < 0 ? '-' : ''

  if (abs >= 1_000_000) {
    return `${sign}$${trimTrailingZero(abs / 1_000_000)}M`
  }
  if (abs >= 1_000) {
    return `${sign}$${trimTrailingZero(abs / 1_000)} mil`
  }
  return `${sign}$${Math.round(abs)}`
}

function trimTrailingZero(value: number): string {
  const rounded = Math.round(value * 10) / 10
  return rounded.toLocaleString('es-AR', { maximumFractionDigits: 1 })
}

export function formatDateTime(isoString: string): string {
  return DATE_TIME_FORMATTER.format(new Date(isoString))
}

/**
 * Short, relative order-list date: "Hoy 11:22" / "Ayer 21:22" for the last
 * two calendar days (America/Argentina/Buenos_Aires), and "dd/mm HH:mm"
 * (no year) otherwise. Day boundaries are computed in the Argentina
 * timezone, not the browser's local timezone. `now` defaults to
 * `Date.now()` and exists only for testing.
 */
export function formatRelativeDate(isoString: string, now: number = Date.now()): string {
  const date = new Date(isoString)
  const todayKey = DAY_KEY_FORMATTER.format(now)
  const dateKey = DAY_KEY_FORMATTER.format(date)

  if (dateKey === todayKey) {
    return `Hoy ${TIME_ONLY_FORMATTER.format(date)}`
  }

  // "Yesterday" is a calendar-day comparison, not an exact 24h window: we
  // subtract one day's worth of milliseconds from `now` and compare day
  // keys (in the Argentina timezone) rather than absolute timestamps, so
  // this stays correct regardless of what time of day `now` is.
  const yesterdayKey = DAY_KEY_FORMATTER.format(now - 24 * 60 * 60 * 1000)
  if (dateKey === yesterdayKey) {
    return `Ayer ${TIME_ONLY_FORMATTER.format(date)}`
  }

  const parts = SHORT_DATE_PART_FORMATTER.formatToParts(date)
  const day = parts.find((part) => part.type === 'day')?.value ?? '??'
  const month = parts.find((part) => part.type === 'month')?.value ?? '??'
  return `${day}/${month} ${TIME_ONLY_FORMATTER.format(date)}`
}

/**
 * Short, human-friendly order code shown in the UI instead of the full UUID:
 * the first 8 characters, uppercased (e.g. "3F2A9B10"). This is also what the
 * buyer search box matches as a prefix against the real order id
 * (see OrderController#listOrders), so copying what's on screen works.
 */
export function formatOrderCode(id: string): string {
  return id.slice(0, 8).toUpperCase()
}

/**
 * Human-friendly age in hours/days (e.g. "5 h", "3 d"), used for "oldest
 * unresolved question" style metrics. Returns an em dash when there is no
 * data (null), which callers use to mean "nothing pending".
 */
export function formatHoursAge(hours: number | null): string {
  if (hours === null) {
    return '—'
  }
  if (hours < 24) {
    return `${hours} h`
  }
  return `${Math.floor(hours / 24)} d`
}

/** Age (in days) at which a pending/unresolved item's relative age is flagged as stale (e.g. shown in red). */
const STALE_AGE_DAYS = 7

export type RelativeAge = {
  /** e.g. "hace 3 h" / "hace 29 d". */
  text: string
  /** True once the age is at or beyond STALE_AGE_DAYS, for callers to style it (e.g. red) as a warning. */
  isStale: boolean
}

/**
 * Relative "age" of a timestamp for pending-item lists (e.g. a question's
 * time since creation), as "hace X h" under a day and "hace X d" from then
 * on. `isStale` flags ages of STALE_AGE_DAYS or more, so the UI can draw
 * attention to questions that have been waiting a long time. `now` defaults
 * to `Date.now()` and exists only for testing.
 */
export function formatRelativeAge(isoString: string, now: number = Date.now()): RelativeAge {
  const elapsedMs = Math.max(0, now - new Date(isoString).getTime())
  const hours = Math.floor(elapsedMs / (60 * 60 * 1000))
  if (hours < 24) {
    return { text: `hace ${hours} h`, isStale: false }
  }
  const days = Math.floor(hours / 24)
  return { text: `hace ${days} d`, isStale: days >= STALE_AGE_DAYS }
}

/**
 * Non-technical "freshness" label for a calculation timestamp, e.g.
 * "Actualizado justo ahora", "Actualizado hace 3 min", "Actualizado hace 2 h".
 * Replaces the old "(datos cacheados hasta 5 min)" cache-oriented wording in
 * the Metrics screen with plain language, regardless of the underlying cache
 * policy. `now` defaults to `Date.now()` and exists only for testing.
 */
export function formatRelativeMinutes(isoString: string, now: number = Date.now()): string {
  const elapsedMs = now - new Date(isoString).getTime()
  const minutes = Math.max(0, Math.round(elapsedMs / 60_000))

  if (minutes < 1) {
    return 'Actualizado justo ahora'
  }
  if (minutes < 60) {
    return `Actualizado hace ${minutes} min`
  }
  const hours = Math.floor(minutes / 60)
  return `Actualizado hace ${hours} h`
}
