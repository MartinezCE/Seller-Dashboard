import type { Role } from './types/auth.types'

/**
 * Where each role lands right after login. SELLER lands on Metrics; OPS
 * always lands on its pending-questions queue.
 */
export function postLoginPathForRole(role: Role): string {
  if (role === 'OPS') {
    return '/ops/questions'
  }
  return '/metrics'
}
