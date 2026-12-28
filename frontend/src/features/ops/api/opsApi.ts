import { httpClient } from '../../../shared/api/httpClient'
import type { QuestionPage } from '../../questions'
import type { OpsQueueFilters, SellerHealth } from '../types/ops.dto'

/** Mirrors OpsQuestionController#listGlobalQueue: last-30-days global unresolved queue, ordered by importance score. */
export async function fetchOpsQuestionQueue(filters: OpsQueueFilters = {}): Promise<QuestionPage> {
  const params: Record<string, number> = {}
  if (filters.page !== undefined) params.page = filters.page
  if (filters.size !== undefined) params.size = filters.size

  const response = await httpClient.get<QuestionPage>('/api/ops/questions', { params })
  return response.data
}

/** Mirrors OpsQuestionController#sellersHealth: one row per seller, live (never cached), no buyer contact data. */
export async function fetchSellersHealth(): Promise<SellerHealth[]> {
  const response = await httpClient.get<SellerHealth[]>('/api/ops/sellers/health')
  return response.data
}
