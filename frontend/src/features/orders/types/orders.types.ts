/** Order domain enum, reused by DTOs and by UI mapping tables (labels/tones/transitions). */
export type OrderStatus =
  | 'CREATED'
  | 'PAID'
  | 'PREPARING'
  | 'SHIPPED'
  | 'DELIVERED'
  | 'CANCELLED'
  | 'RETURNED'
