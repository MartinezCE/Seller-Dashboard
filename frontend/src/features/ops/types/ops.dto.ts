/** Request/response contracts for the Ops API (GET /api/ops/*). */

export type SellerHealth = {
  sellerId: string
  sellerName: string
  ordersLast30Days: number
  openQuestions: number
  urgentOpenQuestions: number
  oldestOpenQuestionAgeHours: number | null
  billedRevenueLast30DaysArs: number
  failedNotifications: number
  /** Current vs previous 7-day block, same formula as the Métricas revenue variation (independent of the 30-day window of the rest of this row). Null when the previous block billed 0. */
  revenueVariationPercentage: number | null
  calculatedAt: string
}

export type OpsQueueFilters = {
  page?: number
  size?: number
}
