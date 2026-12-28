import type { ScoreBreakdown } from '../types/questions.dto'

/**
 * Breakdown of the 0-100 importance score, per the four scoring rules.
 * Collapsed behind a native `<details>` (closed by default) so the card
 * stays compact for sellers who only care about the level; the disclosure
 * is keyboard-accessible and announced by screen readers out of the box.
 */
export function ScoreBreakdownDetail({ breakdown }: { breakdown: ScoreBreakdown }) {
  const rows: [string, number][] = [
    ['Espera', breakdown.waiting],
    ['Valor de la orden', breakdown.orderValue],
    ['Palabras de reclamo', breakdown.complaintKeyword],
    ['Estado de la orden', breakdown.orderStatus],
  ]

  return (
    <details className="group">
      <summary className="w-fit cursor-pointer text-xs font-medium text-gray-500 hover:text-gray-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700">
        ¿Por qué esta prioridad?
      </summary>
      <dl className="mt-2 grid grid-cols-2 gap-x-4 gap-y-1 text-xs text-gray-500 sm:grid-cols-4">
        {rows.map(([label, value]) => (
          <div key={label} className="flex items-center justify-between gap-2 sm:flex-col sm:items-start">
            <dt>{label}</dt>
            <dd className="font-medium text-gray-700">{value} pts</dd>
          </div>
        ))}
      </dl>
    </details>
  )
}
