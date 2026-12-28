import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import { httpClient } from './shared/api/httpClient'
import { renderWithProviders } from './test/renderWithProviders'
import { AppRouter } from './app/AppRouter'

describe('App', () => {
  beforeEach(() => {
    sessionStorage.clear()
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('redirects an unauthenticated visitor to the login screen', async () => {
    renderWithProviders(<AppRouter />, { route: '/orders' })

    await waitFor(() => expect(screen.getByLabelText('Email')).toBeInTheDocument())
  })

  it('shows the orders screen for an already authenticated seller', async () => {
    sessionStorage.setItem('seller-dashboard.accessToken', 'fake-jwt')
    vi.spyOn(httpClient, 'get').mockImplementation((url) => {
      if (url === '/api/me') {
        return Promise.resolve({
          data: { id: '1', email: 'seller@demo.test', role: 'SELLER', sellerId: 'seller-1' },
        } as never)
      }
      if (url === '/api/orders') {
        return Promise.resolve({ data: { orders: [], nextCursor: null } } as never)
      }
      return Promise.reject(new Error(`Unexpected GET ${url}`))
    })

    renderWithProviders(<AppRouter />, { route: '/orders' })

    await waitFor(() => expect(screen.getAllByText('Órdenes').length).toBeGreaterThan(0))
    expect(screen.getByText('seller@demo.test')).toBeInTheDocument()
  })
})
