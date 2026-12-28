import { httpClient } from '../../../shared/api/httpClient'
import type { OrderDetail, OrderListFilters, OrderPage } from '../types/orders.dto'
import type { OrderStatus } from '../types/orders.types'

/** Mirrors OrderController#listOrders: default window is the last 30 days, cursor pagination (20/page, max 100). */
export async function fetchOrders(filters: OrderListFilters): Promise<OrderPage> {
  const params: Record<string, string | number> = {}
  if (filters.status) params.status = filters.status
  if (filters.buyer) params.buyer = filters.buyer
  if (filters.from) params.from = filters.from
  if (filters.to) params.to = filters.to
  if (filters.cursor) params.cursor = filters.cursor
  if (filters.size) params.size = filters.size

  const response = await httpClient.get<OrderPage>('/api/orders', { params })
  return response.data
}

export async function fetchOrder(id: string): Promise<OrderDetail> {
  const response = await httpClient.get<OrderDetail>(`/api/orders/${id}`)
  return response.data
}

export async function updateOrderStatus(id: string, status: OrderStatus): Promise<OrderDetail> {
  const response = await httpClient.patch<OrderDetail>(`/api/orders/${id}/status`, { status })
  return response.data
}
