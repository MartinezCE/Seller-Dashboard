import { useEffect, useState } from 'react'

/**
 * Returns a debounced copy of `value` that only updates after `delayMs` of
 * no changes. Used to avoid firing a request on every keystroke in free-text
 * filters (e.g. the buyer search box): the input itself stays controlled by
 * its own immediate state so it never loses focus or characters, while
 * callers react to this debounced value instead.
 */
export function useDebouncedValue<T>(value: T, delayMs: number): T {
  const [debounced, setDebounced] = useState(value)

  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(value), delayMs)
    return () => window.clearTimeout(timer)
  }, [value, delayMs])

  return debounced
}
