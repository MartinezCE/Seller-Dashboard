import type { ReactNode } from 'react'
import { Button } from './Button'

/**
 * Standard loading/error/empty states for any screen backed by a query, per
 * the UX rule that every data screen must handle all three explicitly. Error
 * state always offers a "Reintentar" action.
 */
export function LoadingView({ label = 'Cargando…' }: { label?: string }) {
  return (
    <div className="flex min-h-[200px] items-center justify-center rounded-lg border border-gray-200 bg-white p-6">
      <p className="text-sm text-gray-500">{label}</p>
    </div>
  )
}

export function ErrorView({
  message = 'No se pudo cargar la información.',
  onRetry,
}: {
  message?: string
  onRetry: () => void
}) {
  return (
    <div className="flex min-h-[200px] flex-col items-center justify-center gap-3 rounded-lg border border-gray-200 bg-white p-6 text-center">
      <p role="alert" className="text-sm text-red-700">
        {message}
      </p>
      <Button type="button" onClick={onRetry}>
        Reintentar
      </Button>
    </div>
  )
}

export function EmptyView({ message, action }: { message: string; action?: ReactNode }) {
  return (
    <div className="flex min-h-[200px] flex-col items-center justify-center gap-3 rounded-lg border border-gray-200 bg-white p-6 text-center">
      <p className="text-sm text-gray-500">{message}</p>
      {action}
    </div>
  )
}
