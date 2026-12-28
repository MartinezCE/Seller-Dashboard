import { useMutation, useQueryClient } from '@tanstack/react-query'
import { updateOrderStatus } from '../api/ordersApi'
import type { OrderDetail } from '../types/orders.dto'
import type { OrderStatus } from '../types/orders.types'

/**
 * Changes an order's status. On success, updates the detail cache in place
 * and invalidates list queries so the listing screen reflects the new status
 * (and version) next time it's visible, without requiring a full refetch of
 * the detail that we already have fresh from the response.
 */
export function useUpdateOrderStatus(orderId: string) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (status: OrderStatus) => updateOrderStatus(orderId, status),
    onSuccess: (updated: OrderDetail) => {
      queryClient.setQueryData(['orders', orderId], updated)
      queryClient.invalidateQueries({ queryKey: ['orders'], exact: false })
    },
  })
}
