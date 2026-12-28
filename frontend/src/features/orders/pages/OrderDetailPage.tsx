import { Link, useParams } from 'react-router-dom'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { ErrorView } from '../../../shared/components/QueryStateView'
import { OrderDetailSkeleton } from '../../../shared/components/Skeleton'
import { formatArs, formatDateTime, formatOrderCode } from '../../../shared/format'
import { useHighlightFromHash } from '../../../shared/useHighlightFromHash'
import { useOrder } from '../hooks/useOrder'
import { OrderItemsTable } from '../components/OrderItemsTable'
import { OrderStatusActions } from '../components/OrderStatusActions'
import { ORDER_STATUS_LABELS, ORDER_STATUS_TONES } from '../components/orderStatusLabels'
import { OrderQuestionList } from '../../questions'

export function OrderDetailPage() {
  const { id } = useParams<{ id: string }>()
  const { data: order, isLoading, isError, refetch } = useOrder(id)

  // Arriving from the pending questions queue via /orders/:id#question-<id>:
  // scroll to and briefly highlight that question once it's rendered.
  useHighlightFromHash(order)

  if (isLoading) {
    return <OrderDetailSkeleton />
  }

  if (isError || !order) {
    return <ErrorView message="No se pudo cargar la orden." onRetry={() => refetch()} />
  }

  return (
    <div className="flex flex-col gap-6">
      <Link to="/orders" className="text-sm font-medium text-blue-700 hover:text-blue-800 hover:underline">
        ← Volver a órdenes
      </Link>

      <div className="flex flex-col gap-4 rounded-lg border border-gray-200 bg-white p-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="flex flex-col gap-1">
            <p className="font-mono text-xs text-gray-500">N.° de orden {formatOrderCode(order.id)}</p>
            <h2 className="text-lg font-semibold text-gray-900">{order.buyerName}</h2>
            {order.buyerEmail && <p className="text-sm text-gray-500">{order.buyerEmail}</p>}
            <p className="text-sm text-gray-500">{formatDateTime(order.createdAt)}</p>
          </div>
          <StatusBadge label={ORDER_STATUS_LABELS[order.status]} tone={ORDER_STATUS_TONES[order.status]} />
        </div>
        <p className="text-xl font-semibold text-gray-900">{formatArs(order.totalArs)}</p>

        <OrderStatusActions orderId={order.id} currentStatus={order.status} />
      </div>

      <div className="flex flex-col gap-3">
        <h3 className="text-sm font-semibold tracking-wide text-gray-500">Ítems</h3>
        <OrderItemsTable items={order.items} />
      </div>

      <div className="flex flex-col gap-3">
        <h3 className="text-sm font-semibold tracking-wide text-gray-500">Preguntas</h3>
        <OrderQuestionList orderId={order.id} />
      </div>
    </div>
  )
}
