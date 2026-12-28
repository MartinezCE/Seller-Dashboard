import { httpClient } from '../../../shared/api/httpClient'
import type { QuestionMetrics, RevenueMetrics } from '../types/metrics.dto'

/** Mirrors MetricsController#revenueMetrics: cached 5 min per seller on the backend. */
export async function fetchRevenueMetrics(): Promise<RevenueMetrics> {
  const response = await httpClient.get<RevenueMetrics>('/api/metrics/revenue')
  return response.data
}

/** Mirrors MetricsController#questionMetrics: always live, last-30-days window. */
export async function fetchQuestionMetrics(): Promise<QuestionMetrics> {
  const response = await httpClient.get<QuestionMetrics>('/api/metrics/questions')
  return response.data
}
