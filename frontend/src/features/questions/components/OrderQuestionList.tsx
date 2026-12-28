import { EmptyView, ErrorView } from '../../../shared/components/QueryStateView'
import { CardListSkeleton } from '../../../shared/components/Skeleton'
import { useOrderQuestions } from '../hooks/useOrderQuestions'
import { QuestionCard } from './QuestionCard'

/** Full list of an order's questions (any status), for the order detail screen. */
export function OrderQuestionList({ orderId }: { orderId: string }) {
  const { data: questions, isLoading, isError, refetch } = useOrderQuestions(orderId)

  if (isLoading) {
    return <CardListSkeleton count={2} />
  }

  if (isError) {
    return <ErrorView message="No se pudieron cargar las preguntas." onRetry={() => refetch()} />
  }

  if (!questions || questions.length === 0) {
    return <EmptyView message="Esta orden todavía no tiene preguntas." />
  }

  return (
    <div className="flex flex-col gap-3">
      {questions.map((question) => (
        <QuestionCard key={question.id} question={question} orderId={orderId} />
      ))}
    </div>
  )
}
