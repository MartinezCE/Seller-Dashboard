import { createContext } from 'react'
import type { CurrentUser } from '../types/auth.types'
import type { LoginCredentials } from '../types/auth.dto'

export type AuthStatus = 'idle' | 'loading' | 'authenticated' | 'unauthenticated'

export type AuthContextValue = {
  status: AuthStatus
  user: CurrentUser | null
  login: (credentials: LoginCredentials) => Promise<CurrentUser>
  logout: () => void
}

/**
 * Split out from AuthContext.tsx so that file can export only the
 * AuthProvider component (react-refresh/only-export-components: Fast
 * Refresh only hot-reloads files that exclusively export components).
 */
export const AuthContext = createContext<AuthContextValue | null>(null)
