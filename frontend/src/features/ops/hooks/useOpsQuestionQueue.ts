import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { fetchOpsQuestionQueue } from '../api/opsApi'
import type { OpsQueueFilters } from '../types/ops.dto'

/**
 * Global unresolved questions queue (all sellers, last 30 days, ordered by
 * importance score). Always live, same as the seller's own queue.
 * `keepPreviousData` avoids a loading flash when paging.
 */
export function useOpsQuestionQueue(filters: OpsQueueFilters) {
  return useQuery({
    queryKey: ['ops', 'questions', 'queue', filters],
    queryFn: () => fetchOpsQuestionQueue(filters),
    placeholderData: keepPreviousData,
  })
}
