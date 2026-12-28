import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Pagination } from '../../../shared/components/Pagination'
import { EmptyView, ErrorView } from '../../../shared/components/QueryStateView'
import { TableSkeleton } from '../../../shared/components/Skeleton'
import { useScrollToTopOnChange } from '../../../shared/useScrollToTopOnChange'
import { useQuestionQueue } from '../hooks/useQuestionQueue'
import { QuestionQueueTable } from '../components/QuestionQueueTable'

const PAGE_SIZE = 10

/**
 * Seller's pending questions queue: unresolved questions of the last 30
 * days, ordered by importance score (ties broken by oldest first, per the
 * backend). Each row links to its order detail to answer/resolve it.
 * `?urgentOnly=true` in the URL (set from the Metrics "Urgentes" card link)
 * narrows the queue to HIGH/CRITICAL questions.
 */
export function PendingQuestionsPage() {
  const [searchParams] = useSearchParams()
  const urgentOnly = searchParams.get('urgentOnly') === 'true'
  const [page, setPage] = useState(0)
  const { data, isLoading, isError, refetch, isFetching } = useQuestionQueue({
    unresolved: true,
    urgentOnly,
    page,
    size: PAGE_SIZE,
  })

  useScrollToTopOnChange(page)

  if (isLoading) {
    return <TableSkeleton rows={8} columns={5} />
  }

  if (isError) {
    return <ErrorView message="No se pudieron cargar las preguntas pendientes." onRetry={() => refetch()} />
  }

  const questions = data?.questions ?? []
  const total = data?.total ?? 0
  const hasNextPage = (page + 1) * PAGE_SIZE < total
  const totalPages = Math.max(1, Math.ceil(total / PAGE_SIZE))

  if (questions.length === 0) {
    return (
      <EmptyView
        message={urgentOnly ? 'No hay preguntas urgentes pendientes.' : 'No hay preguntas pendientes.'}
      />
    )
  }

  return (
    <div className="flex flex-col gap-4">
      <QuestionQueueTable
        questions={questions}
        getOrderHref={(question) => `/orders/${question.orderId}#question-${question.id}`}
      />

      <Pagination
        page={page + 1}
        totalPages={totalPages}
        hasPreviousPage={page > 0}
        hasNextPage={hasNextPage}
        onPrevious={() => setPage((current) => Math.max(0, current - 1))}
        onNext={() => setPage((current) => current + 1)}
        isFetching={isFetching}
      />
    </div>
  )
}
