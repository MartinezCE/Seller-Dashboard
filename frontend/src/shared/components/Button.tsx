import { forwardRef, type ButtonHTMLAttributes } from 'react'

type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & {
  isLoading?: boolean
  /** Text shown while isLoading is true, e.g. "Ingresando…" for a login submit button. Defaults to a generic "Cargando…". */
  loadingText?: string
  variant?: 'primary' | 'secondary' | 'danger'
}

const VARIANT_CLASSES: Record<NonNullable<ButtonProps['variant']>, string> = {
  primary: 'bg-blue-700 text-white hover:bg-blue-800',
  secondary: 'bg-white text-gray-700 ring-1 ring-inset ring-gray-200 hover:bg-gray-50 hover:text-gray-900',
  // Same shape/weight as secondary, only the text/ring turn red: used for
  // destructive, irreversible order actions (cancel/return), never for the
  // primary (blue) call to action.
  danger: 'bg-white text-red-700 ring-1 ring-inset ring-red-200 hover:bg-red-50 hover:text-red-800',
}

/**
 * Action button, ~40px tall for comfortable touch targets per the
 * mobile-first UX rules. `variant="primary"` (default, blue-700/hover
 * blue-800) is the main action; `variant="secondary"` is a neutral/outline
 * button for less prominent actions (e.g. "Previous page"); `variant="danger"`
 * is visually like secondary but with red text/ring, for destructive actions
 * (e.g. cancel/return an order) that are paired with a confirmation dialog.
 * Forwards its ref so callers (e.g. ConfirmDialog) can programmatically focus it.
 */
export const Button = forwardRef<HTMLButtonElement, ButtonProps>(function Button(
  { isLoading = false, loadingText = 'Cargando…', disabled, className, children, variant = 'primary', ...rest },
  ref,
) {
  return (
    <button
      ref={ref}
      className={`inline-flex h-10 items-center justify-center rounded-lg px-4 text-sm font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700 focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-60 ${VARIANT_CLASSES[variant]} ${className ?? ''}`}
      disabled={disabled || isLoading}
      {...rest}
    >
      {isLoading ? loadingText : children}
    </button>
  )
})
