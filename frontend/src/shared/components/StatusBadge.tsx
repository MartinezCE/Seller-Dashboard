import type { Tone } from '../types/status.types'

export type { Tone }

const TONE_CLASSES: Record<Tone, string> = {
  gray: 'bg-gray-100 text-gray-700',
  blue: 'bg-blue-50 text-blue-800',
  green: 'bg-green-50 text-green-700',
  red: 'bg-red-50 text-red-700',
  yellow: 'bg-yellow-50 text-yellow-800',
}

/**
 * Generic colored label that always includes its text (never color-only),
 * per the accessibility rule for status/priority labels. Feature code maps
 * its own domain values (order status, question priority, etc.) to a tone
 * and a human label and passes them in here.
 */
export function StatusBadge({ label, tone = 'gray' }: { label: string; tone?: Tone }) {
  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-1 text-xs font-medium ${TONE_CLASSES[tone]}`}
    >
      {label}
    </span>
  )
}
