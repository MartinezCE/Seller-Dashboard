import { httpClient } from '../../../shared/api/httpClient'
import type { LoginCredentials, TokenResponse } from '../types/auth.dto'
import type { CurrentUser } from '../types/auth.types'

export async function login(credentials: LoginCredentials): Promise<TokenResponse> {
  const response = await httpClient.post<TokenResponse>('/api/auth/tokens', credentials)
  return response.data
}

export async function fetchCurrentUser(): Promise<CurrentUser> {
  const response = await httpClient.get<CurrentUser>('/api/me')
  return response.data
}
