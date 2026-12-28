import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import type { ReactNode } from 'react'

/**
 * Single QueryClient shared by the whole app. Defaults favor the "live"
 * feel required by the product (refetch on window focus/reconnect is the
 * TanStack Query default and is kept so screens like the pending-questions
 * queue refresh when the user comes back to the tab); retries are limited
 * since most of our errors are 4xx (not transient) and shouldn't be retried.
 */
const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      staleTime: 10_000,
    },
  },
})

export function QueryProvider({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
}
