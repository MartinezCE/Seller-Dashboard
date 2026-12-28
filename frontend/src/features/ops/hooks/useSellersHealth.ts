import { useQuery } from '@tanstack/react-query'
import { fetchSellersHealth } from '../api/opsApi'

/** Per-seller health view: always live, never cached (no staleTime). */
export function useSellersHealth() {
  return useQuery({
    queryKey: ['ops', 'sellers', 'health'],
    queryFn: fetchSellersHealth,
  })
}
