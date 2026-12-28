import type { OrderStatus } from '../types/orders.types'
import type { Tone } from '../../../shared/types/status.types'

export const ORDER_STATUS_LABELS: Record<OrderStatus, string> = {
  CREATED: 'Creada',
  PAID: 'Pagada',
  PREPARING: 'En preparación',
  SHIPPED: 'Enviada',
  DELIVERED: 'Entregada',
  CANCELLED: 'Cancelada',
  RETURNED: 'Devuelta',
}

export const ORDER_STATUS_TONES: Record<OrderStatus, Tone> = {
  CREATED: 'gray',
  PAID: 'blue',
  PREPARING: 'yellow',
  SHIPPED: 'blue',
  DELIVERED: 'green',
  // CANCELLED is a neutral/inactive outcome (gray), distinct from RETURNED
  // (red), which flags a post-delivery problem worth more attention.
  CANCELLED: 'gray',
  RETURNED: 'red',
}

/**
 * Mirrors Order#transitionTo on the backend, used only to decide which next
 * statuses to offer in the UI. The backend remains the source of truth and
 * still rejects (409) anything invalid, including concurrent changes.
 */
export const NEXT_STATUSES: Record<OrderStatus, OrderStatus[]> = {
  CREATED: ['PAID', 'CANCELLED'],
  PAID: ['PREPARING', 'CANCELLED'],
  PREPARING: ['SHIPPED', 'CANCELLED'],
  SHIPPED: ['DELIVERED'],
  DELIVERED: ['RETURNED'],
  CANCELLED: [],
  RETURNED: [],
}

/** Transitions that require an explicit confirmation dialog before executing. */
export const STATUSES_REQUIRING_CONFIRMATION: OrderStatus[] = ['CANCELLED', 'RETURNED']

/**
 * Visual variant for the action button of each next status. CANCELLED and
 * RETURNED are destructive/irreversible, so they use the red `danger`
 * variant; every other transition is the main (blue) action.
 */
export const STATUS_BUTTON_VARIANTS: Record<OrderStatus, 'primary' | 'danger'> = {
  CREATED: 'primary',
  PAID: 'primary',
  PREPARING: 'primary',
  SHIPPED: 'primary',
  DELIVERED: 'primary',
  CANCELLED: 'danger',
  RETURNED: 'danger',
}

/** Verb used in the confirm button and action label for statuses requiring confirmation. */
export const STATUS_CONFIRM_VERBS: Partial<Record<OrderStatus, string>> = {
  CANCELLED: 'Cancelar orden',
  RETURNED: 'Marcar como devuelta',
}
