/**
 * Base animated placeholder block. Composed by the feature-specific skeleton
 * layouts below so every loading state mirrors the shape of its final
 * content (table rows, cards, detail sections) instead of a generic spinner.
 */
export function Skeleton({ className = '' }: { className?: string }) {
  return <div className={`animate-pulse rounded-md bg-gray-200 ${className}`} aria-hidden="true" />
}

/** Skeleton for a table-shaped list: header row + N body rows with M columns. */
export function TableSkeleton({ rows = 5, columns = 5 }: { rows?: number; columns?: number }) {
  return (
    <div
      className="overflow-hidden rounded-lg border border-gray-200 bg-white"
      role="status"
      aria-label="Cargando…"
    >
      <div className="border-b border-gray-200 px-4 py-3">
        <div className="flex gap-6">
          {Array.from({ length: columns }).map((_, index) => (
            <Skeleton key={index} className="h-3 w-20" />
          ))}
        </div>
      </div>
      <div className="divide-y divide-gray-100">
        {Array.from({ length: rows }).map((_, rowIndex) => (
          <div key={rowIndex} className="flex gap-6 px-4 py-4">
            {Array.from({ length: columns }).map((_, colIndex) => (
              <Skeleton key={colIndex} className="h-4 w-20" />
            ))}
          </div>
        ))}
      </div>
    </div>
  )
}

/** Skeleton for a card-shaped list (mobile table replacement, question cards, etc.). */
export function CardListSkeleton({ count = 4 }: { count?: number }) {
  return (
    <div className="flex flex-col gap-3" role="status" aria-label="Cargando…">
      {Array.from({ length: count }).map((_, index) => (
        <div key={index} className="flex flex-col gap-3 rounded-lg border border-gray-200 bg-white p-4">
          <div className="flex items-center justify-between gap-3">
            <Skeleton className="h-4 w-24" />
            <Skeleton className="h-5 w-16 rounded-full" />
          </div>
          <Skeleton className="h-3 w-1/2" />
          <Skeleton className="h-3 w-1/3" />
        </div>
      ))}
    </div>
  )
}

/** Skeleton for the order detail screen: header card + items table + questions list. */
export function OrderDetailSkeleton() {
  return (
    <div className="flex flex-col gap-6" role="status" aria-label="Cargando…">
      <Skeleton className="h-4 w-32" />

      <div className="rounded-lg border border-gray-200 bg-white p-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="flex flex-col gap-2">
            <Skeleton className="h-3 w-28" />
            <Skeleton className="h-5 w-40" />
            <Skeleton className="h-3 w-48" />
          </div>
          <Skeleton className="h-6 w-20 rounded-full" />
        </div>
        <Skeleton className="mt-4 h-6 w-32" />
        <Skeleton className="mt-6 h-10 w-full max-w-xs" />
      </div>

      <div className="flex flex-col gap-3">
        <Skeleton className="h-3 w-16" />
        <TableSkeleton rows={3} columns={4} />
      </div>

      <div className="flex flex-col gap-3">
        <Skeleton className="h-3 w-24" />
        <CardListSkeleton count={2} />
      </div>
    </div>
  )
}

/** Skeleton for the metrics dashboard: card grid + chart area. */
export function MetricsSkeleton() {
  return (
    <div className="flex flex-col gap-6" role="status" aria-label="Cargando…">
      <div>
        <Skeleton className="mb-3 h-3 w-24" />
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-24 w-full" />
        </div>
        <Skeleton className="mt-4 h-64 w-full" />
        <Skeleton className="mt-2 h-3 w-56" />
      </div>

      <div>
        <Skeleton className="mb-3 h-3 w-40" />
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Skeleton className="h-20 w-full" />
          <Skeleton className="h-20 w-full" />
          <Skeleton className="h-20 w-full" />
          <Skeleton className="h-20 w-full" />
        </div>
      </div>
    </div>
  )
}
