/** Request/response contracts for the auth API (POST /api/auth/tokens, GET /api/me). */

export type LoginCredentials = {
  email: string
  password: string
}

export type TokenResponse = {
  accessToken: string
  tokenType: string
  expiresIn: number
}
