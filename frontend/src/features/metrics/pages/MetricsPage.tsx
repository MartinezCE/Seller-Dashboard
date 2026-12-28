import { ErrorView } from '../../../shared/components/QueryStateView'
import { MetricsSkeleton } from '../../../shared/components/Skeleton'
import { Change } from '../../../shared/components/Change'
import { formatArs, formatHoursAge, formatRelativeMinutes } from '../../../shared/format'
import { useRevenueMetrics } from '../hooks/useRevenueMetrics'
import { useQuestionMetrics } from '../hooks/useQuestionMetrics'
import { MetricCard } from '../components/MetricCard'
import { RevenueChart } from '../components/RevenueChart'

function formatResponseTime(seconds: number | null): string {
  if (seconds === null) {
    return 'Sin respuestas todavía'
  }
  const hours = seconds / 3600
  if (hours < 1) {
    return `${Math.round(seconds / 60)} min`
  }
  return `${hours.toFixed(1)} h`
}

/**
 * Seller landing page post-login. Revenue cards + chart come from a
 * 5-minute-cached backend endpoint (calculation timestamp shown); question
 * metrics are always live (last 30 days), per the product's cache policy.
 */
export function MetricsPage() {
  const revenue = useRevenueMetrics()
  const questions = useQuestionMetrics()

  if (revenue.isLoading || questions.isLoading) {
    return <MetricsSkeleton />
  }

  if (revenue.isError || !revenue.data) {
    return <ErrorView message="No se pudieron cargar las métricas de facturación." onRetry={() => revenue.refetch()} />
  }

  if (questions.isError || !questions.data) {
    return <ErrorView message="No se pudieron cargar las métricas de preguntas." onRetry={() => questions.refetch()} />
  }

  const { data: revenueData } = revenue
  const { data: questionData } = questions

  return (
    <div className="flex flex-col gap-6">
      <div>
        <h3 className="mb-3 text-sm font-semibold tracking-wide text-gray-500">
          Preguntas (últimos {questionData.windowDays} días)
        </h3>
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <MetricCard label="Sin resolver" value={questionData.unresolvedCount} to="/questions" />
          <MetricCard
            label="Urgentes"
            value={questionData.urgentCount}
            hint="Nivel alto o crítico"
            to="/questions?urgentOnly=true"
          />
          <MetricCard label="Más antigua sin resolver" value={formatHoursAge(questionData.oldestUnresolvedAgeHours)} />
          <MetricCard
            label="Tiempo promedio de respuesta"
            value={formatResponseTime(questionData.averageResponseTimeSeconds)}
          />
        </div>
        <p className="mt-2 text-xs text-gray-500">Datos en vivo · {formatRelativeMinutes(questionData.calculatedAt)}</p>
      </div>

      <div>
        <h3 className="mb-3 text-sm font-semibold tracking-wide text-gray-500">Facturación</h3>
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <MetricCard
            label="Semana actual"
            value={formatArs(revenueData.currentWeekRevenueArs)}
            hint={
              <>
                {revenueData.currentWeekOrderCount} órdenes ·{' '}
                <Change
                  value={revenueData.variationPercentage}
                  suffix="vs. semana anterior"
                  emptyLabel="Sin datos de la semana anterior"
                />
              </>
            }
          />
          <MetricCard
            label="Semana anterior"
            value={formatArs(revenueData.previousWeekRevenueArs)}
            hint={`${revenueData.previousWeekOrderCount} órdenes`}
          />
        </div>
        <div className="mt-4">
          <RevenueChart series={revenueData.weeklySeries} />
        </div>
        <p className="mt-2 text-xs text-gray-500">{formatRelativeMinutes(revenueData.calculatedAt)}</p>
      </div>
    </div>
  )
}
