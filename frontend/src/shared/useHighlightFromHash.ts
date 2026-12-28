import { useEffect } from 'react'
import { useLocation } from 'react-router-dom'

const HIGHLIGHT_CLASSNAMES = ['ring-2', 'ring-blue-700', 'ring-offset-2']
const HIGHLIGHT_DURATION_MS = 2000
const FIND_ELEMENT_RETRY_MS = 100
const FIND_ELEMENT_MAX_ATTEMPTS = 20

/**
 * When the URL has a hash (e.g. navigating from the pending questions queue
 * to `/orders/:id#question-<id>`), scrolls the matching element into view and
 * briefly highlights it with a ring, then removes the highlight.
 *
 * The target element (a question card) is rendered by a nested component
 * with its own async fetch (`OrderQuestionList`/`useOrderQuestions`), so it
 * may not exist in the DOM yet when this effect first runs (only the parent
 * entity, `data`, is guaranteed loaded). We poll briefly for the element
 * instead of depending on the child's fetch state directly, to avoid
 * reaching into another feature's internals from a shared hook.
 */
export function useHighlightFromHash(data: unknown) {
  const location = useLocation()

  useEffect(() => {
    if (!location.hash || !data) {
      return
    }
    const id = location.hash.slice(1)
    let attempts = 0
    let timeoutId: number | undefined

    function tryHighlight() {
      const element = document.getElementById(id)
      if (!element) {
        attempts += 1
        if (attempts < FIND_ELEMENT_MAX_ATTEMPTS) {
          timeoutId = window.setTimeout(tryHighlight, FIND_ELEMENT_RETRY_MS)
        }
        return
      }

      element.scrollIntoView({ behavior: 'smooth', block: 'center' })
      element.classList.add(...HIGHLIGHT_CLASSNAMES)
      timeoutId = window.setTimeout(() => {
        element.classList.remove(...HIGHLIGHT_CLASSNAMES)
      }, HIGHLIGHT_DURATION_MS)
    }

    tryHighlight()

    return () => window.clearTimeout(timeoutId)
  }, [location.hash, data])
}
