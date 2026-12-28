import { Link } from 'react-router-dom'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { formatOrderCode, formatRelativeAge } from '../../../shared/format'
import type { Question } from '../types/questions.dto'
import { PRIORITY_LEVEL_LABELS, PRIORITY_LEVEL_TONES } from './questionLabels'

/**
 * Priority badge showing only the level ("Crítica"), with the numeric score
 * available as an accessible tooltip (native `title`) instead of printed
 * inline — the number was noise for sellers who only care about the level.
 *
 * `relative z-10` keeps this span above the row's stretched link `::after`
 * (used for the clickable buyer cell), which otherwise covers the whole
 * row/card and swallows the hover before it ever reaches this badge —
 * the `title` tooltip would never trigger. Clicking directly on the badge
 * intentionally does not navigate (same as clicking any other non-link text).
 */
function PriorityBadge({ question }: { question: Question }) {
  return (
    <span title={`Puntaje: ${question.score}`} className="relative z-10">
      <StatusBadge label={PRIORITY_LEVEL_LABELS[question.level]} tone={PRIORITY_LEVEL_TONES[question.level]} />
    </span>
  )
}

/**
 * Relative "time waiting" since the question was created ("hace 3 h" /
 * "hace 29 d"), replacing the absolute date/time: sellers care about how
 * long a question has been pending, not the exact timestamp. Stale ages
 * (STALE_AGE_DAYS or more, see shared/format.ts) are shown in red to draw
 * attention.
 */
function QuestionAge({ createdAt }: { createdAt: string }) {
  const age = formatRelativeAge(createdAt)
  return <span className={age.isStale ? 'text-red-600' : 'text-gray-500'}>{age.text}</span>
}

type QuestionQueueTableProps = {
  questions: Question[]
  /**
   * Builds the row's destination (order detail, anchored to the question).
   * When omitted (Ops' read-only queue), the row is not clickable and the
   * order code is shown as plain text.
   */
  getOrderHref?: (question: Question) => string
  /**
   * Shows a "Vendedor" column right after "Prioridad" (Ops' global queue,
   * which spans every seller). Omitted on the seller's own queue, which is
   * implicitly a single seller and doesn't need it.
   */
  showSeller?: boolean
}

/**
 * Shared question queue (priority/text/buyer/order/date): a real `<table>`
 * from `md` up, and a stacked card list below it, used by both the seller's
 * pending questions page and Ops' global queue.
 *
 * When `getOrderHref` is provided, the whole row/card is clickable via a real
 * `<a>` stretched over it (`::after` + `inset-0`), same pattern as
 * `OrderTable`: keyboard, Ctrl+click and middle-click all work, since it's a
 * real link and not an onClick handler on the `<tr>`. The order code is then
 * plain monospace text (not its own link) to avoid nesting links inside the
 * stretched anchor.
 */
export function QuestionQueueTable({ questions, getOrderHref, showSeller = false }: QuestionQueueTableProps) {
  return (
    <>
      <div className="hidden overflow-x-auto rounded-lg border border-gray-200 bg-white md:block">
        <table className="w-full min-w-[640px] text-left text-sm">
          <thead className="border-b border-gray-200 text-xs uppercase tracking-wide text-gray-500">
            <tr>
              <th scope="col" className="px-4 py-3 font-medium">
                Prioridad
              </th>
              {showSeller && (
                <th scope="col" className="px-4 py-3 font-medium">
                  Vendedor
                </th>
              )}
              <th scope="col" className="px-4 py-3 font-medium">
                Pregunta
              </th>
              <th scope="col" className="px-4 py-3 font-medium">
                Comprador
              </th>
              <th scope="col" className="px-4 py-3 font-medium">
                Orden
              </th>
              <th scope="col" className="px-4 py-3 font-medium">
                Espera
              </th>
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-100">
            {questions.map((question) => {
              const href = getOrderHref?.(question)
              return (
                <tr key={question.id} className={href ? 'relative cursor-pointer hover:bg-gray-50' : undefined}>
                  <td className="px-4 py-3">
                    <PriorityBadge question={question} />
                  </td>
                  {showSeller && (
                    <td className="px-4 py-3 text-gray-700">{question.sellerName}</td>
                  )}
                  <td className="max-w-xs truncate px-4 py-3 text-gray-900">{question.text}</td>
                  <td className="px-4 py-3 text-gray-700">
                    {href ? (
                      <Link
                        to={href}
                        className="after:absolute after:inset-0 after:content-[''] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700"
                      >
                        {question.buyerName}
                      </Link>
                    ) : (
                      question.buyerName
                    )}
                  </td>
                  <td className="px-4 py-3 font-mono text-xs text-gray-500">{formatOrderCode(question.orderId)}</td>
                  <td className="px-4 py-3">
                    <QuestionAge createdAt={question.createdAt} />
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>

      <ul className="flex flex-col gap-3 md:hidden">
        {questions.map((question) => {
          const href = getOrderHref?.(question)
          return (
            <li
              key={question.id}
              className={
                href
                  ? 'relative cursor-pointer rounded-lg border border-gray-200 bg-white p-4 hover:bg-gray-50'
                  : 'rounded-lg border border-gray-200 bg-white p-4'
              }
            >
              <div className="flex items-start justify-between gap-3">
                <span className="font-mono text-xs text-gray-500">{formatOrderCode(question.orderId)}</span>
                <PriorityBadge question={question} />
              </div>
              {showSeller && <p className="mt-2 text-sm font-medium text-gray-900">{question.sellerName}</p>}
              <p className="mt-2 text-sm">
                <QuestionAge createdAt={question.createdAt} />
              </p>
              <p className="mt-2 line-clamp-2 text-sm text-gray-900">{question.text}</p>
              <p className="mt-2 text-sm font-medium text-gray-900">
                {href ? (
                  <Link
                    to={href}
                    className="after:absolute after:inset-0 after:content-[''] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700"
                  >
                    {question.buyerName}
                  </Link>
                ) : (
                  question.buyerName
                )}
              </p>
            </li>
          )
        })}
      </ul>
    </>
  )
}
