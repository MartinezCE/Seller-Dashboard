import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { renderWithProviders } from '../../../test/renderWithProviders'
import { httpClient } from '../../../shared/api/httpClient'
import { OpsQuestionsPage } from './OpsQuestionsPage'

const criticalQuestion = {
  id: 'question-1',
  orderId: 'order-1',
  orderItemId: null,
  orderItemTitle: null,
  buyerName: 'Juana Pérez',
  sellerName: 'Tienda Norte',
  text: 'No llegó mi pedido, quiero el reembolso',
  answer: null,
  status: 'OPEN',
  createdAt: '2026-12-01T12:00:00Z',
  answeredAt: null,
  score: 80,
  level: 'CRITICAL',
  breakdown: { waiting: 20, orderValue: 20, complaintKeyword: 30, orderStatus: 10 },
}

describe('OpsQuestionsPage', () => {
  beforeEach(() => {
    sessionStorage.setItem('seller-dashboard.accessToken', 'fake-jwt')
  })

  afterEach(() => {
    vi.restoreAllMocks()
    sessionStorage.clear()
  })

  it('renders the global queue ordered by priority, without a link to order detail', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { questions: [criticalQuestion], page: 0, size: 50, total: 1 },
    } as never)

    renderWithProviders(<OpsQuestionsPage />)

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    // The priority badge now shows only the level; the numeric score moved
    // to an accessible tooltip (title) instead of being printed inline.
    expect(screen.getAllByText('Crítica').length).toBeGreaterThan(0)
    expect(screen.queryByText('Crítica (80)')).not.toBeInTheDocument()
    expect(screen.getAllByTitle('Puntaje: 80').length).toBeGreaterThan(0)
    expect(screen.getAllByText('ORDER-1').length).toBeGreaterThan(0)
    expect(screen.queryByRole('link', { name: 'ORDER-1' })).not.toBeInTheDocument()
    // "Vendedor" is the second column, right after "Prioridad", only in the Ops queue.
    expect(screen.getAllByText('Tienda Norte').length).toBeGreaterThan(0)
  })

  it('shows "Vendedor" as the second table header, after "Prioridad"', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { questions: [criticalQuestion], page: 0, size: 50, total: 1 },
    } as never)

    renderWithProviders(<OpsQuestionsPage />)

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    const headers = screen.getAllByRole('columnheader')
    expect(headers[0]).toHaveTextContent('Prioridad')
    expect(headers[1]).toHaveTextContent('Vendedor')
  })

  it('shows an empty state when there are no pending questions', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { questions: [], page: 0, size: 50, total: 0 },
    } as never)

    renderWithProviders(<OpsQuestionsPage />)

    await waitFor(() =>
      expect(screen.getByText('No hay preguntas pendientes en ningún vendedor.')).toBeInTheDocument(),
    )
  })

  it('shows an error state with retry on failure', async () => {
    vi.spyOn(httpClient, 'get').mockRejectedValueOnce(new Error('network error'))

    renderWithProviders(<OpsQuestionsPage />)

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('No se pudieron cargar las preguntas pendientes.')
  })

  it('paginates forward using the page index against /api/ops/questions', async () => {
    const getSpy = vi
      .spyOn(httpClient, 'get')
      .mockResolvedValueOnce({ data: { questions: [criticalQuestion], page: 0, size: 10, total: 25 } } as never)
      .mockResolvedValueOnce({ data: { questions: [criticalQuestion], page: 1, size: 10, total: 25 } } as never)
    const user = userEvent.setup()

    renderWithProviders(<OpsQuestionsPage />)

    const nextButton = await screen.findByRole('button', { name: 'Siguiente' })
    expect(nextButton).toBeEnabled()

    await user.click(nextButton)

    await waitFor(() =>
      expect(getSpy).toHaveBeenLastCalledWith('/api/ops/questions', {
        params: expect.objectContaining({ page: 1, size: 10 }),
      }),
    )
  })

  it('scrolls back to the top when paging forward', async () => {
    vi.spyOn(httpClient, 'get')
      .mockResolvedValueOnce({ data: { questions: [criticalQuestion], page: 0, size: 10, total: 25 } } as never)
      .mockResolvedValueOnce({ data: { questions: [criticalQuestion], page: 1, size: 10, total: 25 } } as never)
    const scrollToSpy = vi.spyOn(window, 'scrollTo').mockImplementation(() => { })
    const user = userEvent.setup()

    renderWithProviders(<OpsQuestionsPage />)

    const nextButton = await screen.findByRole('button', { name: 'Siguiente' })
    scrollToSpy.mockClear()

    await user.click(nextButton)

    await waitFor(() => expect(scrollToSpy).toHaveBeenCalledWith({ top: 0, behavior: 'smooth' }))
  })

  it('shows "Página X de Y", disabling Anterior/Siguiente at the extremes', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { questions: [criticalQuestion], page: 0, size: 10, total: 25 },
    } as never)

    renderWithProviders(<OpsQuestionsPage />)

    await waitFor(() => expect(screen.getByText('Página 1 de 3')).toBeInTheDocument())
    expect(screen.getByRole('button', { name: 'Anterior' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Siguiente' })).toBeEnabled()
  })
})
