import { useMutation, useQueryClient } from '@tanstack/react-query'
import { resolveQuestion } from '../api/questionsApi'
import type { Question } from '../types/questions.dto'

/**
 * Resolves a question without answering it. Same cache refresh as answering,
 * including the question metrics query that backs the sidebar badge.
 */
export function useResolveQuestion(orderId: string) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (id: string) => resolveQuestion(id),
    onSuccess: (updated: Question) => {
      queryClient.setQueryData<Question[]>(['questions', 'order', orderId], (current) =>
        current?.map((question) => (question.id === updated.id ? updated : question)),
      )
      queryClient.invalidateQueries({ queryKey: ['questions', 'queue'], exact: false })
      queryClient.invalidateQueries({ queryKey: ['metrics', 'questions'] })
    },
  })
}
