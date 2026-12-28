import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { fetchOrders } from '../api/ordersApi'
import type { OrderListFilters } from '../types/orders.dto'

/**
 * Lists orders for the current cursor/filters. `keepPreviousData` avoids a
 * loading flash when paging forward (shows the previous page while the next
 * one loads) and the query key includes every filter so changing any of
 * them (status, buyer, dates, cursor) triggers a fresh fetch.
 */
export function useOrders(filters: OrderListFilters) {
  return useQuery({
    queryKey: ['orders', filters],
    queryFn: () => fetchOrders(filters),
    placeholderData: keepPreviousData,
  })
}
