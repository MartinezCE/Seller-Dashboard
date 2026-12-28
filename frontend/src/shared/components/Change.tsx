const PERCENT_FORMATTER = new Intl.NumberFormat('es-AR', {
  maximumFractionDigits: 1,
  signDisplay: 'exceptZero',
})

type ChangeProps = {
  /** Percentage variation vs. the previous period. Null/undefined/NaN when there's no previous-period data to compare against. */
  value: number | null | undefined
  /** Short label describing what's being compared, e.g. "vs. semana anterior". Omit to show only the arrow + percentage. */
  suffix?: string
  /**
   * Message shown (in gray, no arrow) when there's no finite previous-period
   * value to compare — null, undefined or NaN (e.g. a division by zero
   * upstream never reaches the user as "NaN%"). Defaults to a compact "—".
   */
  emptyLabel?: string
}

/**
 * Renders a percentage variation as an arrow + colored text (never color
 * alone, per the accessibility rule for status/priority labels): green ▲ for
 * an increase, red ▼ for a decrease, gray = for no change, and a gray
 * empty-state label when there's no finite previous-period value to compare.
 */
export function Change({ value, suffix, emptyLabel = '—' }: ChangeProps) {
  if (!Number.isFinite(value)) {
    return <span className="text-gray-500">{emptyLabel}</span>
  }

  const numericValue = value as number

  if (numericValue === 0) {
    return (
      <span className="text-gray-500">
        = {PERCENT_FORMATTER.format(0).replace('+', '')}%{suffix ? ` ${suffix}` : ''}
      </span>
    )
  }

  const isPositive = numericValue > 0
  const arrow = isPositive ? '▲' : '▼'
  const colorClass = isPositive ? 'text-green-700' : 'text-red-700'

  return (
    <span className={colorClass}>
      {arrow} {PERCENT_FORMATTER.format(numericValue)}%{suffix ? ` ${suffix}` : ''}
    </span>
  )
}
