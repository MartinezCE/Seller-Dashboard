import axios from 'axios'
import { baseURL } from '../../config/api'

const TOKEN_STORAGE_KEY = 'seller-dashboard.accessToken'

/**
 * Shared axios instance for all feature `api/` modules. Attaches the JWT
 * (from sessionStorage) to every request and normalizes a 401 response into
 * a logout + redirect to /login, since an expired/invalid token is never
 * recoverable without a fresh login.
 *
 * `shared/` must not import from `features/` or `app/` (one-way dependency
 * rule), so the redirect is done via a plain location change plus clearing
 * storage directly here, instead of calling into the auth feature.
 */
export const httpClient = axios.create({ baseURL })

export function getStoredToken(): string | null {
  return sessionStorage.getItem(TOKEN_STORAGE_KEY)
}

export function setStoredToken(token: string): void {
  sessionStorage.setItem(TOKEN_STORAGE_KEY, token)
}

export function clearStoredToken(): void {
  sessionStorage.removeItem(TOKEN_STORAGE_KEY)
}

httpClient.interceptors.request.use((config) => {
  const token = getStoredToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

httpClient.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401) {
      clearStoredToken()
      if (window.location.pathname !== '/login') {
        window.location.assign('/login')
      }
    }
    return Promise.reject(error)
  },
)
