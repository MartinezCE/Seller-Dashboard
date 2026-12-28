import { useCallback, useMemo, useRef } from 'react'
import { useSearchParams } from 'react-router-dom'
import type { OrderListFilters } from '../types/orders.dto'
import type { OrderStatus } from '../types/orders.types'

const VALID_STATUSES: OrderStatus[] = [
  'CREATED',
  'PAID',
  'PREPARING',
  'SHIPPED',
  'DELIVERED',
  'CANCELLED',
  'RETURNED',
]

/**
 * Keeps order list filters (status, buyer, date range, cursor) in the URL
 * querystring, per the product requirement that filters are shareable/
 * bookmarkable and survive a refresh. Changing a filter other than the
 * cursor resets pagination back to the first page.
 */
export function useOrderFilters() {
  const [searchParams, setSearchParams] = useSearchParams()

  const filters: OrderListFilters = useMemo(() => {
    const statusParam = searchParams.get('status')
    const status = VALID_STATUSES.includes(statusParam as OrderStatus)
      ? (statusParam as OrderStatus)
      : undefined
    return {
      status,
      buyer: searchParams.get('buyer') ?? undefined,
      from: searchParams.get('from') ?? undefined,
      to: searchParams.get('to') ?? undefined,
      cursor: searchParams.get('cursor') ?? undefined,
    }
  }, [searchParams])

  // The API only hands back a forward cursor, so we keep a client-side stack
  // of previously-seen cursors to support a "Previous page" action too. The
  // 1-based page number is tracked alongside it purely for display ("Página
  // X de Y"); the API itself stays cursor-based.
  const cursorHistory = useRef<string[]>([])
  const currentPage = useRef(1)

  const setFilters = useCallback(
    (next: Partial<OrderListFilters>) => {
      // Any filter change other than paging starts back at the first page:
      // reset the client-side cursor bookkeeping to match.
      if (!('cursor' in next)) {
        cursorHistory.current = []
        currentPage.current = 1
      }
      setSearchParams((prev) => {
        const params = new URLSearchParams(prev)
        for (const [key, value] of Object.entries(next)) {
          if (value) {
            params.set(key, String(value))
          } else {
            params.delete(key)
          }
        }
        if (!('cursor' in next)) {
          params.delete('cursor')
        }
        return params
      })
    },
    [setSearchParams],
  )

  const goToNextPage = useCallback(
    (nextCursor: string | null) => {
      if (!nextCursor) return
      const current = searchParams.get('cursor')
      cursorHistory.current.push(current ?? '')
      currentPage.current += 1
      setFilters({ cursor: nextCursor })
    },
    [searchParams, setFilters],
  )

  const goToPreviousPage = useCallback(() => {
    const previous = cursorHistory.current.pop()
    currentPage.current = Math.max(1, currentPage.current - 1)
    setFilters({ cursor: previous || undefined })
  }, [setFilters])

  const hasPreviousPage = cursorHistory.current.length > 0

  /** Clears every filter (status, buyer, dates) and pagination state, resetting the URL to just the route. */
  const clearFilters = useCallback(() => {
    cursorHistory.current = []
    currentPage.current = 1
    setSearchParams(new URLSearchParams())
  }, [setSearchParams])

  return {
    filters,
    setFilters,
    goToNextPage,
    goToPreviousPage,
    hasPreviousPage,
    clearFilters,
    currentPage: currentPage.current,
  }
}