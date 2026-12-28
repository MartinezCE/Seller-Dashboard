import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { fetchQuestionQueue } from '../api/questionsApi'
import type { QuestionQueueFilters } from '../types/questions.dto'

/**
 * Seller's pending questions queue (unresolved, last 30 days, ordered by
 * importance score). `keepPreviousData` avoids a loading flash when paging.
 */
export function useQuestionQueue(filters: QuestionQueueFilters) {
  return useQuery({
    queryKey: ['questions', 'queue', filters],
    queryFn: () => fetchQuestionQueue(filters),
    placeholderData: keepPreviousData,
  })
}
