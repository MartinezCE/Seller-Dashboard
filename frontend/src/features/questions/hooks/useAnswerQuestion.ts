import { useMutation, useQueryClient } from '@tanstack/react-query'
import { answerQuestion } from '../api/questionsApi'
import type { Question } from '../types/questions.dto'

/**
 * Answers a question (auto-resolves it). On success, refreshes both the
 * order's question list and the pending queue, since the question moves
 * out of "unresolved" immediately (questions are always live, no cache).
 * Also invalidates the question metrics query, which backs the sidebar's
 * pending-count badge.
 */
export function useAnswerQuestion(orderId: string) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ id, answer }: { id: string; answer: string }) => answerQuestion(id, answer),
    onSuccess: (updated: Question) => {
      queryClient.setQueryData<Question[]>(['questions', 'order', orderId], (current) =>
        current?.map((question) => (question.id === updated.id ? updated : question)),
      )
      queryClient.invalidateQueries({ queryKey: ['questions', 'queue'], exact: false })
      queryClient.invalidateQueries({ queryKey: ['metrics', 'questions'] })
    },
  })
}
