import type { InputHTMLAttributes } from 'react'

type FormFieldProps = InputHTMLAttributes<HTMLInputElement> & {
  label: string
  id: string
  errorMessage?: string | null
}

/**
 * Labeled text input with accessible error reporting (role="alert").
 * Shared across features that collect form input (starting with auth/login).
 */
export function FormField({ label, id, errorMessage, className, ...inputProps }: FormFieldProps) {
  return (
    <div className="flex flex-col gap-1">
      <label htmlFor={id} className="text-sm font-medium text-gray-900">
        {label}
      </label>
      <input
        id={id}
        className={`h-10 rounded-lg border border-gray-200 px-3 text-sm text-gray-900 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700 ${className ?? ''}`}
        aria-invalid={Boolean(errorMessage)}
        aria-describedby={errorMessage ? `${id}-error` : undefined}
        {...inputProps}
      />
      {errorMessage ? (
        <p id={`${id}-error`} role="alert" className="text-sm text-red-700">
          {errorMessage}
        </p>
      ) : null}
    </div>
  )
}
