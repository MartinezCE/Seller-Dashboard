import { Navigate } from 'react-router-dom'
import { postLoginPathForRole, useAuth } from '../features/auth'

/** Sends an authenticated user from "/" to their role's landing page. */
export function HomeRedirect() {
  const { user } = useAuth()
  if (!user) {
    return <Navigate to="/login" replace />
  }
  return <Navigate to={postLoginPathForRole(user.role)} replace />
}
