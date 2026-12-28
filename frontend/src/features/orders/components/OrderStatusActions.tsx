import { useState } from 'react'
import { Button } from '../../../shared/components/Button'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { getHttpStatus } from '../../../shared/api/httpError'
import { formatOrderCode } from '../../../shared/format'
import { useUpdateOrderStatus } from '../hooks/useUpdateOrderStatus'
import type { OrderStatus } from '../types/orders.types'
import {
  NEXT_STATUSES,
  ORDER_STATUS_LABELS,
  STATUS_BUTTON_VARIANTS,
  STATUS_CONFIRM_VERBS,
  STATUSES_REQUIRING_CONFIRMATION,
} from './orderStatusLabels'

type OrderStatusActionsProps = {
  orderId: string
  currentStatus: OrderStatus
}

function errorMessageFor(status: number | undefined): string {
  if (status === 409) {
    return 'La orden cambió de estado mientras tanto. Volvé a cargarla e intentá de nuevo.'
  }
  return 'No se pudo cambiar el estado de la orden.'
}

/**
 * Renders the valid next-status actions for an order. CANCELLED and
 * RETURNED require explicit confirmation before executing, per the product
 * requirement. The backend remains the source of truth for the transition
 * (a stale view can still get a 409, surfaced as an inline error).
 */
export function OrderStatusActions({ orderId, currentStatus }: OrderStatusActionsProps) {
  const [pendingStatus, setPendingStatus] = useState<OrderStatus | null>(null)
  const mutation = useUpdateOrderStatus(orderId)
  const nextStatuses = NEXT_STATUSES[currentStatus]
  const orderCode = formatOrderCode(orderId)

  if (nextStatuses.length === 0) {
    return null
  }

  function handleClick(status: OrderStatus) {
    mutation.reset()
    if (STATUSES_REQUIRING_CONFIRMATION.includes(status)) {
      setPendingStatus(status)
      return
    }
    mutation.mutate(status)
  }

  function handleConfirm() {
    if (pendingStatus) {
      mutation.mutate(pendingStatus, {
        onSuccess: () => setPendingStatus(null),
      })
    }
  }

  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-wrap gap-3">
        {nextStatuses.map((status) => (
          <Button
            key={status}
            type="button"
            variant={STATUS_BUTTON_VARIANTS[status]}
            onClick={() => handleClick(status)}
            isLoading={mutation.isPending && pendingStatus === null && mutation.variables === status}
          >
            Marcar como {ORDER_STATUS_LABELS[status]}
          </Button>
        ))}
      </div>
      {mutation.isError ? (
        <p role="alert" className="text-sm text-red-700">
          {errorMessageFor(getHttpStatus(mutation.error))}
        </p>
      ) : null}
      {pendingStatus ? (
        <ConfirmDialog
          title={`Confirmar: ${ORDER_STATUS_LABELS[pendingStatus]}`}
          description={`Orden ${orderCode}: esta acción va a marcar la orden como "${ORDER_STATUS_LABELS[pendingStatus]}". No se puede deshacer.`}
          confirmLabel={STATUS_CONFIRM_VERBS[pendingStatus] ?? 'Confirmar'}
          cancelLabel="Volver"
          isConfirming={mutation.isPending}
          onConfirm={handleConfirm}
          onCancel={() => setPendingStatus(null)}
        />
      ) : null}
    </div>
  )
}
