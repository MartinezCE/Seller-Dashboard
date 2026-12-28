import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import { renderWithProviders } from '../test/renderWithProviders'
import { httpClient } from '../shared/api/httpClient'
import { AppLayout } from './AppLayout'

const sellerUser = { id: '1', email: 'seller@demo.test', role: 'SELLER' as const, sellerId: 'seller-1' }
const opsUser = { id: '2', email: 'ops@demo.test', role: 'OPS' as const, sellerId: null }

const questionMetrics = {
  unresolvedCount: 0,
  urgentCount: 0,
  oldestUnresolvedAt: null,
  oldestUnresolvedAgeHours: null,
  averageResponseTimeSeconds: null,
  windowDays: 30,
  calculatedAt: '2026-12-12T10:00:00Z',
}

function mockGet(user: typeof sellerUser | typeof opsUser, unresolvedCount: number) {
  return vi.spyOn(httpClient, 'get').mockImplementation((url) => {
    if (url === '/api/me') {
      return Promise.resolve({ data: user } as never)
    }
    if (url === '/api/metrics/questions') {
      return Promise.resolve({ data: { ...questionMetrics, unresolvedCount } } as never)
    }
    return Promise.reject(new Error(`Unexpected GET ${url}`))
  })
}

describe('AppLayout pending questions badge', () => {
  beforeEach(() => {
    sessionStorage.setItem('seller-dashboard.accessToken', 'fake-jwt')
  })

  afterEach(() => {
    vi.restoreAllMocks()
    sessionStorage.clear()
  })

  it('shows the unresolved count badge next to "Preguntas pendientes" for a seller', async () => {
    mockGet(sellerUser, 7)

    renderWithProviders(<AppLayout>content</AppLayout>)

    const link = await screen.findByRole('link', { name: /Preguntas pendientes/ })
    await waitFor(() => expect(link).toHaveTextContent('7'))
  })

  it('hides the badge when there are no unresolved questions', async () => {
    mockGet(sellerUser, 0)

    renderWithProviders(<AppLayout>content</AppLayout>)

    const link = await screen.findByRole('link', { name: /Preguntas pendientes/ })
    await waitFor(() => expect(link).not.toHaveTextContent(/\d/))
  })

  it('does not request question metrics for the OPS role', async () => {
    const getSpy = mockGet(opsUser, 3)

    renderWithProviders(<AppLayout>content</AppLayout>)

    await screen.findByText(opsUser.email)
    expect(getSpy).not.toHaveBeenCalledWith('/api/metrics/questions')
  })
})

describe('AppLayout branding and tab title', () => {
  beforeEach(() => {
    sessionStorage.setItem('seller-dashboard.accessToken', 'fake-jwt')
  })

  afterEach(() => {
    vi.restoreAllMocks()
    sessionStorage.clear()
    document.title = ''
  })

  it('shows "Panel del vendedor" as the sidebar brand', async () => {
    mockGet(sellerUser, 0)

    renderWithProviders(<AppLayout>content</AppLayout>, { route: '/metrics' })

    // Rendered both as the sidebar brand and (for an unmatched/fallback
    // route) the header title, so assert at least one match exists.
    const matches = await screen.findAllByText('Panel del vendedor')
    expect(matches.length).toBeGreaterThan(0)
  })

  it('sets the tab title to "Sección · Panel del vendedor" for the current route', async () => {
    mockGet(sellerUser, 0)

    renderWithProviders(<AppLayout>content</AppLayout>, { route: '/metrics' })

    await screen.findByText(sellerUser.email)
    await waitFor(() => expect(document.title).toBe('Métricas · Panel del vendedor'))
  })

  it('shows "Operaciones" as the sidebar brand for an Ops user', async () => {
    mockGet(opsUser, 0)

    renderWithProviders(<AppLayout>content</AppLayout>, { route: '/ops/sellers' })

    const matches = await screen.findAllByText('Operaciones')
    expect(matches.length).toBeGreaterThan(0)
  })

  it('sets the tab title to "Sección · Operaciones" for an Ops user', async () => {
    mockGet(opsUser, 0)

    renderWithProviders(<AppLayout>content</AppLayout>, { route: '/ops/sellers' })

    await screen.findByText(opsUser.email)
    await waitFor(() => expect(document.title).toBe('Vendedores · Operaciones'))
  })

  it('does not show the nav group title for the Ops role (single group)', async () => {
    mockGet(opsUser, 0)

    renderWithProviders(<AppLayout>content</AppLayout>, { route: '/ops/sellers' })

    await screen.findByRole('link', { name: 'Vendedores' })
    expect(screen.queryByText('Operaciones', { selector: 'p' })).not.toBeInTheDocument()
  })

  it('shows the nav group titles for the seller role (multiple groups)', async () => {
    mockGet(sellerUser, 0)

    renderWithProviders(<AppLayout>content</AppLayout>, { route: '/metrics' })

    await screen.findByText(sellerUser.email)
    expect(screen.getByText('Resumen', { selector: 'p' })).toBeInTheDocument()
    expect(screen.getByText('Gestión', { selector: 'p' })).toBeInTheDocument()
  })
})
