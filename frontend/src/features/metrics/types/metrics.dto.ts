/** Request/response contracts for the metrics API (GET /api/metrics/*). */

export type WeeklyRevenuePoint = {
  weekStart: string
  weekEnd: string
  revenueArs: number
  orderCount: number
}

export type RevenueMetrics = {
  currentWeekRevenueArs: number
  currentWeekOrderCount: number
  previousWeekRevenueArs: number
  previousWeekOrderCount: number
  /** Null when the previous week billed 0 (variation is undefined in that case). */
  variationPercentage: number | null
  calculatedAt: string
  weeklySeries: WeeklyRevenuePoint[]
}

export type QuestionMetrics = {
  unresolvedCount: number
  urgentCount: number
  oldestUnresolvedAt: string | null
  oldestUnresolvedAgeHours: number | null
  averageResponseTimeSeconds: number | null
  windowDays: number
  calculatedAt: string
}
