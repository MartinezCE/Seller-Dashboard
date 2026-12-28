import { useQuery } from '@tanstack/react-query'
import { fetchQuestionMetrics } from '../api/metricsApi'

/**
 * Question metrics are always live on the backend (no cache), so no staleTime
 * override here. `enabled` lets callers (e.g. the sidebar badge, OPS-safe)
 * skip the request entirely for roles that don't have access to it.
 */
export function useQuestionMetrics({ enabled = true }: { enabled?: boolean } = {}) {
  return useQuery({
    queryKey: ['metrics', 'questions'],
    queryFn: fetchQuestionMetrics,
    enabled,
  })
}
