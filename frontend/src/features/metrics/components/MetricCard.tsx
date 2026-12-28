import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'

type MetricCardProps = {
  label: string
  value: ReactNode
  hint?: ReactNode
  /** When set, the whole card becomes a link (e.g. "Sin resolver" → /questions). */
  to?: string
}

/** A single summary metric: label, big value, and an optional small hint below. */
export function MetricCard({ label, value, hint, to }: MetricCardProps) {
  const content = (
    <>
      <p className="text-xs font-semibold tracking-wide text-gray-500">{label}</p>
      <p className="text-2xl font-semibold text-gray-900">{value}</p>
      {hint && <p className="text-xs text-gray-500">{hint}</p>}
    </>
  )

  if (to) {
    return (
      <Link
        to={to}
        className="flex flex-col gap-1 rounded-lg border border-gray-200 bg-white p-4 hover:border-blue-700 hover:bg-blue-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700"
      >
        {content}
      </Link>
    )
  }

  return <div className="flex flex-col gap-1 rounded-lg border border-gray-200 bg-white p-4">{content}</div>
}
