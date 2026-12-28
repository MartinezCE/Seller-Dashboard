import { useEffect } from 'react'

const DEFAULT_APP_NAME = 'Panel del vendedor'

/**
 * Sets the browser tab title to "Sección · Nombre de app" (or just the
 * section when no app name is given, e.g. the login screen, which has no
 * role yet to pick a name from). Falls back to just the app name when no
 * section is given. `appName` defaults to "Panel del vendedor" (the seller
 * app name) for screens that don't need to vary it by role; `AppLayout`
 * passes "Operaciones" explicitly for Ops screens. Restores the previous
 * title on unmount so it never leaks across unrelated mounts (e.g. in tests
 * that render multiple components in sequence).
 */
export function useDocumentTitle(section?: string, appName: string = DEFAULT_APP_NAME) {
  useEffect(() => {
    const previousTitle = document.title
    if (section && appName) {
      document.title = `${section} · ${appName}`
    } else {
      document.title = section || appName
    }
    return () => {
      document.title = previousTitle
    }
  }, [section, appName])
}
