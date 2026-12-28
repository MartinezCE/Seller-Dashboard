import type { OrderStatus } from './orders.types'

/** Request/response contracts for the orders API (GET/PATCH /api/orders*). */

export type OrderSummary = {
  id: string
  buyerId: string
  buyerName: string
  /** Seller-only contact data for their own buyer; never shown in an Ops view. */
  buyerEmail: string | null
  status: OrderStatus
  currency: string
  totalArs: number
  itemCount: number
  createdAt: string
  /** True when the order has at least one OPEN question (same criterion as the pending questions queue). */
  hasOpenQuestions: boolean
}

export type OrderItem = {
  id: string
  productId: string
  productTitle: string
  quantity: number
  unitPriceArs: number
}

export type OrderDetail = {
  id: string
  buyerId: string
  buyerName: string
  /** Seller-only contact data for their own buyer; never shown in an Ops view. */
  buyerEmail: string | null
  status: OrderStatus
  currency: string
  totalArs: number
  items: OrderItem[]
  version: number
  createdAt: string
}

export type OrderPage = {
  orders: OrderSummary[]
  nextCursor: string | null
  /** Total orders matching the current filters (ignoring the cursor), across all pages. */
  totalCount: number
}

export type OrderListFilters = {
  status?: OrderStatus
  /** Free-text, case-insensitive partial match on the buyer's name or email (see OrderController#listOrders). */
  buyer?: string
  from?: string
  to?: string
  cursor?: string
  size?: number
}
