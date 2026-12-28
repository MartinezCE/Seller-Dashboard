import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import { renderWithProviders } from '../../../test/renderWithProviders'
import { httpClient } from '../../../shared/api/httpClient'
import { SellersHealthPage } from './SellersHealthPage'

const sellerHealthy = {
  sellerId: 'seller-1',
  sellerName: 'Tienda Norte',
  ordersLast30Days: 120,
  openQuestions: 2,
  urgentOpenQuestions: 0,
  oldestOpenQuestionAgeHours: 5,
  billedRevenueLast30DaysArs: 500000,
  failedNotifications: 0,
  revenueVariationPercentage: 12.5,
  calculatedAt: '2026-12-12T10:00:00Z',
}

const sellerAtRisk = {
  sellerId: 'seller-2',
  sellerName: 'Tienda Sur',
  ordersLast30Days: 40,
  openQuestions: 8,
  urgentOpenQuestions: 3,
  oldestOpenQuestionAgeHours: 72,
  billedRevenueLast30DaysArs: 120000,
  failedNotifications: 2,
  revenueVariationPercentage: -8.3,
  calculatedAt: '2026-12-12T10:00:00Z',
}

const sellerNoPreviousData = {
  sellerId: 'seller-3',
  sellerName: 'Tienda Este',
  ordersLast30Days: 5,
  openQuestions: 0,
  urgentOpenQuestions: 0,
  oldestOpenQuestionAgeHours: null,
  billedRevenueLast30DaysArs: 3000,
  failedNotifications: 0,
  revenueVariationPercentage: null,
  calculatedAt: '2026-12-12T10:00:00Z',
}

describe('SellersHealthPage', () => {
  beforeEach(() => {
    sessionStorage.setItem('seller-dashboard.accessToken', 'fake-jwt')
  })

  afterEach(() => {
    vi.restoreAllMocks()
    sessionStorage.clear()
  })

  it('renders one row per seller with its health summary', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({ data: [sellerHealthy, sellerAtRisk] } as never)

    renderWithProviders(<SellersHealthPage />)

    await waitFor(() => expect(screen.getByText('Tienda Norte')).toBeInTheDocument())
    expect(screen.getByText('Tienda Sur')).toBeInTheDocument()
    expect(screen.getByText('3')).toBeInTheDocument()
    expect(screen.getByText('3 d')).toBeInTheDocument()
  })

  it('renders the revenue variation column with up/down/no-data cases', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: [sellerHealthy, sellerAtRisk, sellerNoPreviousData],
    } as never)

    renderWithProviders(<SellersHealthPage />)

    await waitFor(() => expect(screen.getByText('Tienda Norte')).toBeInTheDocument())
    expect(screen.getByText('▲ +12,5%')).toBeInTheDocument()
    expect(screen.getByText('▼ -8,3%')).toBeInTheDocument()

    const noDataRow = screen.getByText('Tienda Este').closest('tr')
    expect(noDataRow).not.toBeNull()
    const variationCell = noDataRow!.querySelector(
      'td[title="Facturación de los últimos 7 días vs los 7 días anteriores"]',
    )
    expect(variationCell).toHaveTextContent('—')
  })

  it('shows an empty state when there are no sellers', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({ data: [] } as never)

    renderWithProviders(<SellersHealthPage />)

    await waitFor(() => expect(screen.getByText('No hay vendedores para mostrar.')).toBeInTheDocument())
  })

  it('shows an error state with retry on failure', async () => {
    vi.spyOn(httpClient, 'get').mockRejectedValueOnce(new Error('network error'))

    renderWithProviders(<SellersHealthPage />)

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('No se pudo cargar la salud de los vendedores.')
  })
})
