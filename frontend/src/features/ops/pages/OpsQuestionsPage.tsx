import { useState } from 'react'
import { Pagination } from '../../../shared/components/Pagination'
import { EmptyView, ErrorView } from '../../../shared/components/QueryStateView'
import { TableSkeleton } from '../../../shared/components/Skeleton'
import { useScrollToTopOnChange } from '../../../shared/useScrollToTopOnChange'
import { QuestionQueueTable } from '../../questions'
import { useOpsQuestionQueue } from '../hooks/useOpsQuestionQueue'

const PAGE_SIZE = 10

/**
 * Ops' global unresolved questions queue: every seller, last 30 days,
 * ordered by importance score. Read-only — no link to order detail, since
 * that screen is seller-only and Ops never sees buyer contact data anyway.
 */
export function OpsQuestionsPage() {
  const [page, setPage] = useState(0)
  const { data, isLoading, isError, refetch, isFetching } = useOpsQuestionQueue({ page, size: PAGE_SIZE })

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
    return <EmptyView message="No hay preguntas pendientes en ningún vendedor." />
  }

  return (
    <div className="flex flex-col gap-4">
      <QuestionQueueTable questions={questions} showSeller />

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
