import { useQuery } from '@tanstack/react-query'
import { fetchOrderQuestions } from '../api/questionsApi'

/** Lists every question of an order (any status), shown in the order detail screen. */
export function useOrderQuestions(orderId: string | undefined) {
  return useQuery({
    queryKey: ['questions', 'order', orderId],
    queryFn: () => fetchOrderQuestions(orderId as string),
    enabled: Boolean(orderId),
  })
}
