import { useQuery } from '@tanstack/react-query'
import { fetchRevenueMetrics } from '../api/metricsApi'

/**
 * Revenue metrics. The backend caches this per seller for 5 minutes, so a
 * matching staleTime here avoids extra client-side refetches that would just
 * return the same cached value.
 */
export function useRevenueMetrics() {
  return useQuery({
    queryKey: ['metrics', 'revenue'],
    queryFn: fetchRevenueMetrics,
    staleTime: 5 * 60 * 1000,
  })
}
