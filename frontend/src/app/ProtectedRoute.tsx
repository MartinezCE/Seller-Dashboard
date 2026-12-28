import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { useAuth, type Role } from '../features/auth'

type ProtectedRouteProps = {
  children: ReactNode
  allowedRoles?: Role[]
}

/**
 * Gates a route behind authentication (redirects to /login, preserving the
 * attempted path so LoginPage can send the user back) and, optionally,
 * behind a role allow-list (redirects to the user's own home otherwise,
 * since a 403-like client-side block for the wrong role is just a redirect,
 * not an error screen).
 */
export function ProtectedRoute({ children, allowedRoles }: ProtectedRouteProps) {
  const { status, user } = useAuth()
  const location = useLocation()

  if (status === 'idle' || status === 'loading') {
    return (
      <div className="flex min-h-screen items-center justify-center bg-gray-50">
        <p className="text-sm text-gray-500">Cargando…</p>
      </div>
    )
  }

  if (status === 'unauthenticated' || !user) {
    return <Navigate to="/login" state={{ from: location.pathname }} replace />
  }

  if (allowedRoles && !allowedRoles.includes(user.role)) {
    return <Navigate to="/" replace />
  }

  return <>{children}</>
}
