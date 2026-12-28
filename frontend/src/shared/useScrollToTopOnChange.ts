import { useEffect } from 'react'

/**
 * Scrolls the window back to the top whenever `dependency` changes (page
 * number, cursor, etc.), so paging through a long table doesn't leave the
 * user stranded mid-scroll looking at a table that just swapped rows out
 * from under them. Skips the very first render (mount), only firing on
 * actual page-to-page transitions.
 */
export function useScrollToTopOnChange(dependency: unknown) {
  useEffect(() => {
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }, [dependency])
}
