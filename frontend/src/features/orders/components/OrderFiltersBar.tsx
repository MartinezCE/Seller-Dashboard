import { useEffect, useRef, useState, type ChangeEvent } from 'react'
import { Button } from '../../../shared/components/Button'
import { useDebouncedValue } from '../../../shared/useDebouncedValue'
import type { OrderListFilters } from '../types/orders.dto'
import type { OrderStatus } from '../types/orders.types'
import { ORDER_STATUS_LABELS } from './orderStatusLabels'

const ALL_STATUSES = Object.keys(ORDER_STATUS_LABELS) as OrderStatus[]
const BUYER_SEARCH_DEBOUNCE_MS = 400

/**
 * Base classes shared by every filter control. The focus ring is a separate
 * `focus-visible:ring-*` (not the border), so it stays visible and distinct
 * even when the "has a value" border/background below is also applied.
 */
const FILTER_CONTROL_BASE_CLASSES =
  'h-10 rounded-lg border px-3 text-sm text-gray-900 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700'

/**
 * A filter control gets a blue-700 border + blue-50 background whenever it
 * currently holds a value, so applied filters are obviously visible at a
 * glance — including after the control loses focus and after a page reload
 * (this only depends on the value, not on focus/interaction state).
 */
function filterControlClasses(hasValue: boolean): string {
  return `${FILTER_CONTROL_BASE_CLASSES} ${hasValue ? 'border-blue-700 bg-blue-50' : 'border-gray-200'}`
}

type OrderFiltersBarProps = {
  filters: OrderListFilters
  onChange: (next: Partial<Omit<OrderListFilters, 'size' | 'cursor'>>) => void
  onClear: () => void
}

/**
 * Filter controls for the order list (status, buyer search, date range).
 * Single column on mobile, row on larger screens, per the responsive rules.
 *
 * The buyer search box keeps its own local state (`buyerInput`) so every
 * keystroke stays fully responsive (never loses focus/characters) while a
 * debounced value (400ms of inactivity) is what actually propagates to
 * `onChange` and triggers a request — typing several letters quickly fires
 * only one query, not one per keystroke.
 */
export function OrderFiltersBar({ filters, onChange, onClear }: OrderFiltersBarProps) {
  const [buyerInput, setBuyerInput] = useState(filters.buyer ?? '')
  const debouncedBuyer = useDebouncedValue(buyerInput, BUYER_SEARCH_DEBOUNCE_MS)
  // Tracks whether the last propagated value already matches the debounced
  // one, so we don't re-fire onChange when filters.buyer is what set
  // buyerInput in the first place (e.g. after "Limpiar filtros" or back/forward).
  const lastPropagated = useRef(filters.buyer ?? '')

  // Keep the input in sync when the filter changes from outside (clear button,
  // browser back/forward), without fighting the user's own typing.
  useEffect(() => {
    if (filters.buyer !== lastPropagated.current) {
      setBuyerInput(filters.buyer ?? '')
      lastPropagated.current = filters.buyer ?? ''
    }
  }, [filters.buyer])

  useEffect(() => {
    if (debouncedBuyer !== lastPropagated.current) {
      lastPropagated.current = debouncedBuyer
      onChange({ buyer: debouncedBuyer || undefined })
    }
    // onChange identity is stable enough per render cycle here; including it
    // would re-run this on every parent render without changing behavior.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [debouncedBuyer])

  function handleStatusChange(event: ChangeEvent<HTMLSelectElement>) {
    const value = event.target.value
    onChange({ status: value ? (value as OrderStatus) : undefined })
  }

  function handleBuyerInputChange(event: ChangeEvent<HTMLInputElement>) {
    setBuyerInput(event.target.value)
  }

  function handleFromChange(event: ChangeEvent<HTMLInputElement>) {
    const value = event.target.value
    onChange({ from: value ? new Date(value).toISOString() : undefined })
  }

  function handleToChange(event: ChangeEvent<HTMLInputElement>) {
    const value = event.target.value
    onChange({ to: value ? new Date(value).toISOString() : undefined })
  }

  function handleClear() {
    setBuyerInput('')
    lastPropagated.current = ''
    onClear()
  }

  const hasAnyFilter = Boolean(filters.status || filters.buyer || filters.from || filters.to)

  return (
    <div className="flex flex-col gap-4 rounded-lg border border-gray-200 bg-white p-4 sm:flex-row sm:flex-wrap sm:items-end">
      <div className="flex flex-col gap-1">
        <label htmlFor="filter-status" className="text-sm font-medium text-gray-900">
          Estado
        </label>
        <select
          id="filter-status"
          value={filters.status ?? ''}
          onChange={handleStatusChange}
          className={filterControlClasses(Boolean(filters.status))}
        >
          <option value="">Todos</option>
          {ALL_STATUSES.map((status) => (
            <option key={status} value={status}>
              {ORDER_STATUS_LABELS[status]}
            </option>
          ))}
        </select>
      </div>

      <div className="flex flex-col gap-1">
        <label htmlFor="filter-buyer" className="text-sm font-medium text-gray-900">
          Comprador u orden
        </label>
        <input
          id="filter-buyer"
          type="text"
          value={buyerInput}
          onChange={handleBuyerInputChange}
          className={filterControlClasses(Boolean(buyerInput))}
          placeholder="Buscar orden o comprador"
        />
      </div>

      <div className="flex flex-col gap-1">
        <label htmlFor="filter-from" className="text-sm font-medium text-gray-900">
          Desde
        </label>
        <input
          id="filter-from"
          type="date"
          value={filters.from ? filters.from.slice(0, 10) : ''}
          onChange={handleFromChange}
          className={filterControlClasses(Boolean(filters.from))}
        />
      </div>

      <div className="flex flex-col gap-1">
        <label htmlFor="filter-to" className="text-sm font-medium text-gray-900">
          Hasta
        </label>
        <input
          id="filter-to"
          type="date"
          value={filters.to ? filters.to.slice(0, 10) : ''}
          onChange={handleToChange}
          className={filterControlClasses(Boolean(filters.to))}
        />
      </div>

      <Button type="button" variant="secondary" onClick={handleClear} disabled={!hasAnyFilter}>
        Limpiar filtros
      </Button>
    </div>
  )
}
