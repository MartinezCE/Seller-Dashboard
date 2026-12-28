import { CartesianGrid, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { formatArs, formatArsShort } from '../../../shared/format'
import type { WeeklyRevenuePoint } from '../types/metrics.dto'

/** Short label for a week block, e.g. "01/12". */
function weekLabel(point: WeeklyRevenuePoint): string {
  const date = new Date(point.weekStart)
  return new Intl.DateTimeFormat('es-AR', {
    timeZone: 'America/Argentina/Buenos_Aires',
    day: '2-digit',
    month: '2-digit',
  }).format(date)
}

/**
 * Line chart of the 6-week billing series (oldest first, as returned by the
 * backend). Y axis is forced to start at 0, per the UX requirement.
 */
export function RevenueChart({ series }: { series: WeeklyRevenuePoint[] }) {
  const data = series.map((point) => ({
    week: weekLabel(point),
    revenue: point.revenueArs,
  }))

  return (
    <div className="w-full rounded-lg border border-gray-200 bg-white p-4">
      <h3 className="mb-2 text-sm font-medium text-gray-900">Facturación semanal</h3>
      <div className="h-64 w-full">
        <ResponsiveContainer width="100%" height="100%">
          <LineChart data={data} margin={{ top: 8, right: 16, left: 8, bottom: 8 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="#e5e7eb" />
            <XAxis dataKey="week" tick={{ fontSize: 12, fill: '#6b7280' }} />
            <YAxis
              domain={[0, 'auto']}
              tick={{ fontSize: 12, fill: '#6b7280' }}
              tickFormatter={(value: number) => formatArsShort(value)}
              width={64}
            />
            <Tooltip
              formatter={(value) => formatArs(Number(value))}
              labelFormatter={(label) => `Semana del ${label}`}
            />
            <Line type="monotone" dataKey="revenue" stroke="#1d4ed8" strokeWidth={2} dot={{ r: 3 }} />
          </LineChart>
        </ResponsiveContainer>
      </div>
    </div>
  )
}
