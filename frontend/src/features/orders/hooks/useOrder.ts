import { useQuery } from '@tanstack/react-query'
import { fetchOrder } from '../api/ordersApi'

/** Fetches a single order's detail. 404 (own error or cross-seller) surfaces via isError. */
export function useOrder(id: string | undefined) {
  return useQuery({
    queryKey: ['orders', id],
    queryFn: () => fetchOrder(id as string),
    enabled: Boolean(id),
  })
}
