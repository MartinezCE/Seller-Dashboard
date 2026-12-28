import { EmptyView, ErrorView } from '../../../shared/components/QueryStateView'
import { TableSkeleton } from '../../../shared/components/Skeleton'
import { Pagination } from '../../../shared/components/Pagination'
import { useScrollToTopOnChange } from '../../../shared/useScrollToTopOnChange'
import { useOrderFilters } from '../hooks/useOrderFilters'
import { useOrders } from '../hooks/useOrders'
import { OrderFiltersBar } from '../components/OrderFiltersBar'
import { OrderTable } from '../components/OrderTable'

const PAGE_SIZE = 10

/**
 * Order list screen: filters reflected in the URL querystring, cursor-based
 * pagination (forward only, per the API). Handles loading/error/empty
 * explicitly, per the UX rules for data screens.
 */
export function OrderListPage() {
  const { filters, setFilters, goToNextPage, goToPreviousPage, hasPreviousPage, clearFilters, currentPage } =
    useOrderFilters()
  const { data, isLoading, isError, refetch, isFetching } = useOrders({ ...filters, size: PAGE_SIZE })

  useScrollToTopOnChange(currentPage)

  if (isLoading) {
    return <TableSkeleton rows={8} columns={7} />
  }

  if (isError) {
    return <ErrorView message="No se pudieron cargar las órdenes." onRetry={() => refetch()} />
  }

  const orders = data?.orders ?? []
  const total = data?.totalCount ?? 0
  const totalPages = Math.max(1, Math.ceil(total / PAGE_SIZE))

  return (
    <div className="flex flex-col gap-4">
      <OrderFiltersBar filters={filters} onChange={setFilters} onClear={clearFilters} />

      {orders.length === 0 ? (
        <EmptyView message="No hay órdenes para los filtros seleccionados." />
      ) : (
        <>
          <OrderTable orders={orders} />
          <Pagination
            page={currentPage}
            totalPages={totalPages}
            hasPreviousPage={hasPreviousPage}
            hasNextPage={Boolean(data?.nextCursor)}
            onPrevious={goToPreviousPage}
            onNext={() => goToNextPage(data?.nextCursor ?? null)}
            isFetching={isFetching}
          />
        </>
      )}
    </div>
  )
}
