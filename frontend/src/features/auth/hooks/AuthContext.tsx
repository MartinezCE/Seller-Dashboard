import { useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { clearStoredToken, getStoredToken, setStoredToken } from '../../../shared/api/httpClient'
import { fetchCurrentUser, login as loginRequest } from '../api/authApi'
import type { CurrentUser } from '../types/auth.types'
import type { LoginCredentials } from '../types/auth.dto'
import { AuthContext, type AuthStatus } from './authContextValue'

/**
 * Holds the authenticated user in memory and keeps it in sync with the JWT
 * in sessionStorage (see ADR 0001). On mount, if a token is already present
 * (e.g. page refresh) it re-fetches /api/me to restore the session; a 401
 * from the shared http client clears storage and this provider just reflects
 * that as "unauthenticated" on the next check.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<AuthStatus>('idle')
  const [user, setUser] = useState<CurrentUser | null>(null)
  const queryClient = useQueryClient()

  useEffect(() => {
    const token = getStoredToken()
    if (!token) {
      setStatus('unauthenticated')
      return
    }
    setStatus('loading')
    fetchCurrentUser()
      .then((currentUser) => {
        setUser(currentUser)
        setStatus('authenticated')
      })
      .catch(() => {
        clearStoredToken()
        setStatus('unauthenticated')
      })
  }, [])

  const login = useCallback(async (credentials: LoginCredentials) => {
    // Never reuse cached server data across sessions (it belongs to another seller).
    queryClient.clear()
    const token = await loginRequest(credentials)
    setStoredToken(token.accessToken)
    const currentUser = await fetchCurrentUser()
    setUser(currentUser)
    setStatus('authenticated')
    return currentUser
  }, [queryClient])

  const logout = useCallback(() => {
    clearStoredToken()
    queryClient.clear()
    setUser(null)
    setStatus('unauthenticated')
  }, [queryClient])

  const value = useMemo(() => ({ status, user, login, logout }), [status, user, login, logout])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
