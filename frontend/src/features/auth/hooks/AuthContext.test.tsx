import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook } from '@testing-library/react'
import type { ReactNode } from 'react'
import { describe, expect, it } from 'vitest'
import { AuthProvider } from './AuthContext'
import { useAuth } from './useAuth'

describe('AuthProvider', () => {
  it('clears the query cache on logout so the next user never sees the previous seller data', () => {
    sessionStorage.clear()
    const queryClient = new QueryClient()
    queryClient.setQueryData(['metrics', 'revenue'], { currentWeekRevenue: 123 })
    const wrapper = ({ children }: { children: ReactNode }) => (
      <QueryClientProvider client={queryClient}>
        <AuthProvider>{children}</AuthProvider>
      </QueryClientProvider>
    )

    const { result } = renderHook(() => useAuth(), { wrapper })
    act(() => result.current.logout())

    expect(queryClient.getQueryData(['metrics', 'revenue'])).toBeUndefined()
  })
})
