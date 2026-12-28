import { StatusBadge } from '../../../shared/components/StatusBadge'
import { EmptyView, ErrorView } from '../../../shared/components/QueryStateView'
import { TableSkeleton } from '../../../shared/components/Skeleton'
import { Change } from '../../../shared/components/Change'
import { formatArs, formatDateTime, formatHoursAge } from '../../../shared/format'
import { useSellersHealth } from '../hooks/useSellersHealth'

/**
 * Ops' per-seller health view: one row per seller, live (never cached),
 * 30-day operational summary. No buyer contact data, per the Ops read-only
 * scope.
 */
export function SellersHealthPage() {
  const { data, isLoading, isError, refetch } = useSellersHealth()

  if (isLoading) {
    return <TableSkeleton rows={6} columns={8} />
  }

  if (isError) {
    return <ErrorView message="No se pudo cargar la salud de los vendedores." onRetry={() => refetch()} />
  }

  const sellers = data ?? []

  if (sellers.length === 0) {
    return <EmptyView message="No hay vendedores para mostrar." />
  }

  return (
    <div className="overflow-x-auto rounded-lg border border-gray-200 bg-white">
      <table className="w-full min-w-[800px] text-left text-sm">
        <thead className="border-b border-gray-200 text-xs uppercase tracking-wide text-gray-500">
          <tr>
            <th scope="col" className="px-4 py-3 font-medium">
              Vendedor
            </th>
            <th scope="col" className="px-4 py-3 font-medium">
              Órdenes (30d)
            </th>
            <th scope="col" className="px-4 py-3 font-medium">
              Facturación (30d)
            </th>
            <th
              scope="col"
              className="px-4 py-3 font-medium"
              title="Facturación de los últimos 7 días vs los 7 días anteriores"
            >
              Var. 7d
            </th>
            <th scope="col" className="px-4 py-3 font-medium">
              Preguntas abiertas
            </th>
            <th scope="col" className="px-4 py-3 font-medium">
              Urgentes
            </th>
            <th scope="col" className="px-4 py-3 font-medium">
              Más antigua sin resolver
            </th>
            <th scope="col" className="px-4 py-3 font-medium">
              Notificaciones fallidas
            </th>
          </tr>
        </thead>
        <tbody className="divide-y divide-gray-100">
          {sellers.map((seller) => (
            <tr key={seller.sellerId} className="hover:bg-gray-50">
              <td className="px-4 py-3 font-medium text-gray-900">{seller.sellerName}</td>
              <td className="px-4 py-3 text-gray-700">{seller.ordersLast30Days}</td>
              <td className="px-4 py-3 text-gray-700">{formatArs(seller.billedRevenueLast30DaysArs)}</td>
              <td className="px-4 py-3" title="Facturación de los últimos 7 días vs los 7 días anteriores">
                <Change value={seller.revenueVariationPercentage} />
              </td>
              <td className="px-4 py-3 text-gray-700">{seller.openQuestions}</td>
              <td className="px-4 py-3">
                {seller.urgentOpenQuestions > 0 ? (
                  <span className="whitespace-nowrap">
                    <StatusBadge label={`${seller.urgentOpenQuestions}`} tone="red" />
                  </span>
                ) : (
                  <span className="text-gray-500">0</span>
                )}
              </td>
              <td className="px-4 py-3 text-gray-500">{formatHoursAge(seller.oldestOpenQuestionAgeHours)}</td>
              <td className="px-4 py-3">
                {seller.failedNotifications > 0 ? (
                  <StatusBadge label={`${seller.failedNotifications}`} tone="yellow" />
                ) : (
                  <span className="text-gray-500">0</span>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      {sellers[0] && (
        <p className="border-t border-gray-100 px-4 py-2 text-xs text-gray-500">
          Datos en vivo, calculado {formatDateTime(sellers[0].calculatedAt)}
        </p>
      )}
    </div>
  )
}
