import { Link } from 'react-router-dom'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { formatArs, formatOrderCode, formatRelativeDate } from '../../../shared/format'
import type { OrderSummary } from '../types/orders.dto'
import { ORDER_STATUS_LABELS, ORDER_STATUS_TONES } from './orderStatusLabels'

/**
 * Order list: a real `<table>` from `md` up, and a stacked card list below
 * it (id, status, date, total, primary action), per the responsive rule
 * that data tables never force horizontal scroll on mobile — only one of
 * the two is ever in the DOM's visible layout at a time via `hidden`/`md:*`.
 *
 * The whole row is clickable via a "stretched link" (a `relative` row with
 * an absolutely-positioned `<a>` covering it, placed in the buyer cell):
 * this is a real `<a href>`, so keyboard tab order, Ctrl/Cmd-click, and
 * middle-click all work like any other link — unlike an `onClick` on `<tr>`.
 * Other interactive elements in the row must get `relative z-10` to stay
 * clickable above the stretched link.
 */
/**
 * Speech-bubble icon flagging an order with at least one open (unresolved)
 * question, shown next to the buyer's name. Plain inline SVG (no icon
 * library), with an accessible label since the icon alone doesn't repeat the
 * "open question" text anywhere nearby.
 */
function OpenQuestionIcon() {
  return (
    <svg
      viewBox="0 0 20 20"
      fill="currentColor"
      className="inline-block h-4 w-4 shrink-0 text-blue-700"
      role="img"
      aria-label="Tiene una pregunta sin responder"
    >
      <title>Tiene una pregunta sin responder</title>
      <path
        fillRule="evenodd"
        d="M2 5a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H7.414l-3.707 3.707A1 1 0 0 1 2 17V5Z"
        clipRule="evenodd"
      />
    </svg>
  )
}

export function OrderTable({ orders }: { orders: OrderSummary[] }) {
  return (
    <>
      <div className="hidden overflow-x-auto rounded-lg border border-gray-200 bg-white md:block">
        {/* `table-layout: auto` (Tailwind doesn't ship a utility for it) so
            leftover horizontal space is distributed across every column by
            the browser, instead of one column (e.g. Comprador) absorbing
            all of it via an explicit flexible/100% width. */}
        <table className="min-w-full text-left text-sm" style={{ tableLayout: 'auto' }}>
          <thead className="border-b border-gray-200 text-xs uppercase tracking-wide text-gray-500">
            <tr>
              <th scope="col" className="whitespace-nowrap px-4 py-3 font-medium">
                Comprador
              </th>
              <th scope="col" className="whitespace-nowrap px-4 py-3 font-medium">
                Estado
              </th>
              <th scope="col" className="whitespace-nowrap px-4 py-3 text-right font-medium">
                Total
              </th>
              <th scope="col" className="whitespace-nowrap px-4 py-3 text-right font-medium">
                Ítems
              </th>
              <th scope="col" className="whitespace-nowrap px-4 py-3 font-medium">
                Fecha
              </th>
              <th scope="col" className="whitespace-nowrap px-4 py-3 font-medium">
                N° de orden
              </th>
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-100">
            {orders.map((order) => (
              <tr key={order.id} className="relative hover:bg-gray-50">
                <td className="whitespace-nowrap px-4 py-3 font-medium text-gray-900">
                  <Link
                    to={`/orders/${order.id}`}
                    className="static inline-flex items-center gap-1.5 before:absolute before:inset-0 before:content-[''] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-blue-700"
                  >
                    {order.buyerName}
                    {order.hasOpenQuestions && <OpenQuestionIcon />}
                  </Link>
                </td>
                <td className="whitespace-nowrap px-4 py-3">
                  <StatusBadge label={ORDER_STATUS_LABELS[order.status]} tone={ORDER_STATUS_TONES[order.status]} />
                </td>
                <td className="whitespace-nowrap px-4 py-3 text-right tabular-nums text-gray-700">
                  {formatArs(order.totalArs)}
                </td>
                <td className="whitespace-nowrap px-4 py-3 text-right tabular-nums text-gray-700">
                  {order.itemCount}
                </td>
                <td className="whitespace-nowrap px-4 py-3 text-gray-500">{formatRelativeDate(order.createdAt)}</td>
                <td className="whitespace-nowrap px-4 py-3 text-left font-mono text-xs text-gray-500">
                  {formatOrderCode(order.id)}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <ul className="flex flex-col gap-3 md:hidden">
        {orders.map((order) => (
          <li key={order.id} className="rounded-lg border border-gray-200 bg-white p-4">
            <div className="flex items-start justify-between gap-3">
              <span className="font-mono text-xs text-gray-500">{formatOrderCode(order.id)}</span>
              <StatusBadge label={ORDER_STATUS_LABELS[order.status]} tone={ORDER_STATUS_TONES[order.status]} />
            </div>
            <p className="mt-2 text-sm text-gray-500">{formatRelativeDate(order.createdAt)}</p>
            <div className="mt-2 flex items-center justify-between gap-3">
              <span className="inline-flex items-center gap-1.5 font-medium text-gray-900">
                {order.buyerName}
                {order.hasOpenQuestions && <OpenQuestionIcon />}
              </span>
              <span className="text-sm font-semibold text-gray-900">{formatArs(order.totalArs)}</span>
            </div>
            <Link
              to={`/orders/${order.id}`}
              className="mt-3 inline-flex h-10 w-full items-center justify-center rounded-lg border border-gray-200 text-sm font-medium text-blue-700 hover:bg-gray-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700"
            >
              Ver detalle
            </Link>
          </li>
        ))}
      </ul>
    </>
  )
}
