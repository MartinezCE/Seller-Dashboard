/** Domain types for the authenticated user, reused across the app (not tied to a single API call's shape). */

export type Role = 'SELLER' | 'OPS'

export type CurrentUser = {
  id: string
  email: string
  role: Role
  sellerId: string | null
}
