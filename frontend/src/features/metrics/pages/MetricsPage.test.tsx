import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes } from 'react-router-dom'
import { renderWithProviders } from '../../../test/renderWithProviders'
import { httpClient } from '../../../shared/api/httpClient'
import { MetricsPage } from './MetricsPage'

const revenueMetrics = {
  currentWeekRevenueArs: 150000,
  currentWeekOrderCount: 12,
  previousWeekRevenueArs: 100000,
  previousWeekOrderCount: 9,
  variationPercentage: 50,
  calculatedAt: '2026-12-12T10:00:00Z',
  weeklySeries: [
    { weekStart: '2026-11-07', weekEnd: '2026-11-13', revenueArs: 80000, orderCount: 6 },
    { weekStart: '2026-11-14', weekEnd: '2026-11-20', revenueArs: 90000, orderCount: 7 },
    { weekStart: '2026-11-21', weekEnd: '2026-11-27', revenueArs: 95000, orderCount: 8 },
    { weekStart: '2026-11-28', weekEnd: '2026-12-04', revenueArs: 100000, orderCount: 8 },
    { weekStart: '2026-12-05', weekEnd: '2026-12-11', revenueArs: 100000, orderCount: 9 },
    { weekStart: '2026-12-12', weekEnd: '2026-12-18', revenueArs: 150000, orderCount: 12 },
  ],
}

const questionMetrics = {
  unresolvedCount: 4,
  urgentCount: 2,
  oldestUnresolvedAt: '2026-12-10T10:00:00Z',
  oldestUnresolvedAgeHours: 48,
  averageResponseTimeSeconds: 7200,
  windowDays: 30,
  calculatedAt: '2026-12-12T10:00:00Z',
}

function mockMetricsGet() {
  return vi.spyOn(httpClient, 'get').mockImplementation((url) => {
    if (url === '/api/metrics/revenue') {
      return Promise.resolve({ data: revenueMetrics } as never)
    }
    if (url === '/api/metrics/questions') {
      return Promise.resolve({ data: questionMetrics } as never)
    }
    return Promise.reject(new Error(`Unexpected GET ${url}`))
  })
}

describe('MetricsPage', () => {
  beforeEach(() => {
    sessionStorage.setItem('seller-dashboard.accessToken', 'fake-jwt')
  })

  afterEach(() => {
    vi.restoreAllMocks()
    sessionStorage.clear()
  })

  it('renders revenue and question metric cards on success', async () => {
    mockMetricsGet()

    renderWithProviders(<MetricsPage />)

    await waitFor(() => expect(screen.getByText('$ 150.000,00')).toBeInTheDocument())
    expect(screen.getByText('$ 100.000,00')).toBeInTheDocument()
    expect(screen.getByText(/▲ \+50% vs\. semana anterior/)).toBeInTheDocument()
    expect(screen.getByText('4')).toBeInTheDocument()
    expect(screen.getByText('2')).toBeInTheDocument()
    expect(screen.getByText('2 d')).toBeInTheDocument()
    expect(screen.getByText('2.0 h')).toBeInTheDocument()
  })

  it('shows "sin datos" when the previous week billed zero (null variation)', async () => {
    vi.spyOn(httpClient, 'get').mockImplementation((url) => {
      if (url === '/api/metrics/revenue') {
        return Promise.resolve({
          data: { ...revenueMetrics, previousWeekRevenueArs: 0, previousWeekOrderCount: 0, variationPercentage: null },
        } as never)
      }
      if (url === '/api/metrics/questions') {
        return Promise.resolve({ data: questionMetrics } as never)
      }
      return Promise.reject(new Error(`Unexpected GET ${url}`))
    })

    renderWithProviders(<MetricsPage />)

    await waitFor(() => expect(screen.getByText('Sin datos de la semana anterior')).toBeInTheDocument())
  })

  it('shows an error state with retry when revenue metrics fail to load', async () => {
    vi.spyOn(httpClient, 'get').mockImplementation((url) => {
      if (url === '/api/metrics/revenue') {
        return Promise.reject(new Error('network error'))
      }
      return Promise.resolve({ data: questionMetrics } as never)
    })

    renderWithProviders(<MetricsPage />)

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('No se pudieron cargar las métricas de facturación.')
  })

  it('shows an error state with retry when question metrics fail to load', async () => {
    vi.spyOn(httpClient, 'get').mockImplementation((url) => {
      if (url === '/api/metrics/revenue') {
        return Promise.resolve({ data: revenueMetrics } as never)
      }
      return Promise.reject(new Error('network error'))
    })

    renderWithProviders(<MetricsPage />)

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('No se pudieron cargar las métricas de preguntas.')
  })

  it('shows a placeholder for average response time when there are no answered questions yet', async () => {
    vi.spyOn(httpClient, 'get').mockImplementation((url) => {
      if (url === '/api/metrics/revenue') {
        return Promise.resolve({ data: revenueMetrics } as never)
      }
      if (url === '/api/metrics/questions') {
        return Promise.resolve({
          data: { ...questionMetrics, averageResponseTimeSeconds: null },
        } as never)
      }
      return Promise.reject(new Error(`Unexpected GET ${url}`))
    })

    renderWithProviders(<MetricsPage />)

    await waitFor(() => expect(screen.getByText('Sin respuestas todavía')).toBeInTheDocument())
  })

  it('"Sin resolver" card links to /questions and "Urgentes" links to /questions?urgentOnly=true', async () => {
    mockMetricsGet()
    const user = userEvent.setup()

    renderWithProviders(
      <Routes>
        <Route path="/" element={<MetricsPage />} />
        <Route path="/questions" element={<div>Cola de preguntas</div>} />
      </Routes>,
    )

    await waitFor(() => expect(screen.getByText('4')).toBeInTheDocument())

    const unresolvedLink = screen.getByRole('link', { name: /Sin resolver/ })
    expect(unresolvedLink).toHaveAttribute('href', '/questions')

    const urgentLink = screen.getByRole('link', { name: /Urgentes/ })
    expect(urgentLink).toHaveAttribute('href', '/questions?urgentOnly=true')

    await user.click(urgentLink)
    await waitFor(() => expect(screen.getByText('Cola de preguntas')).toBeInTheDocument())
  })
})
