import { Button } from './Button'

type PaginationProps = {
  /** 1-based current page number. */
  page: number
  totalPages: number
  hasPreviousPage: boolean
  hasNextPage: boolean
  onPrevious: () => void
  onNext: () => void
  isFetching?: boolean
}

/**
 * Single pager used by every paginated list screen (orders, seller's
 * pending questions, Ops' global questions queue), so all three share the
 * exact same layout: "Página X de Y" centered, Anterior/Siguiente as a
 * symmetric pair (same `secondary` variant, same size) on each side,
 * disabled at the start/end so the layout never jumps. In mobile it's a
 * single row (`justify-between`: Anterior · page info · Siguiente); in
 * desktop the page info sits on the left and the buttons on the right. Pure
 * presentation — each page computes its own page/totalPages (cursor-based
 * or offset-based) and passes them in here.
 */
export function Pagination({
  page,
  totalPages,
  hasPreviousPage,
  hasNextPage,
  onPrevious,
  onNext,
  isFetching = false,
}: PaginationProps) {
  return (
    <div className="flex items-center justify-between gap-3">
      <Button type="button" variant="secondary" onClick={onPrevious} disabled={!hasPreviousPage}>
        Anterior
      </Button>
      <p className="text-center text-sm text-gray-500">
        Página {page} de {totalPages}
        {isFetching ? <span className="hidden sm:inline"> · Actualizando…</span> : null}
      </p>
      <Button type="button" variant="secondary" onClick={onNext} disabled={!hasNextPage}>
        Siguiente
      </Button>
    </div>
  )
}
