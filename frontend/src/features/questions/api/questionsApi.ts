import { httpClient } from '../../../shared/api/httpClient'
import type { Question, QuestionPage, QuestionQueueFilters } from '../types/questions.dto'

/** Mirrors QuestionController#listOrderQuestions: all questions of an order, newest rules + score computed on the fly. */
export async function fetchOrderQuestions(orderId: string): Promise<Question[]> {
  const response = await httpClient.get<Question[]>(`/api/orders/${orderId}/questions`)
  return response.data
}

/** Mirrors QuestionController#listPendingQuestions: last-30-days queue ordered by importance score. */
export async function fetchQuestionQueue(filters: QuestionQueueFilters = {}): Promise<QuestionPage> {
  const params: Record<string, string | number | boolean> = {
    unresolved: filters.unresolved ?? true,
    urgentOnly: filters.urgentOnly ?? false,
  }
  if (filters.page !== undefined) params.page = filters.page
  if (filters.size !== undefined) params.size = filters.size

  const response = await httpClient.get<QuestionPage>('/api/questions', { params })
  return response.data
}

/** Mirrors QuestionController#answerQuestion: answering resolves the question automatically. */
export async function answerQuestion(id: string, answer: string): Promise<Question> {
  const response = await httpClient.post<Question>(`/api/questions/${id}/answers`, { answer })
  return response.data
}

/** Mirrors QuestionController#updateStatus: resolves a question without answering it. */
export async function resolveQuestion(id: string): Promise<Question> {
  const response = await httpClient.patch<Question>(`/api/questions/${id}/status`, { status: 'RESOLVED' })
  return response.data
}
