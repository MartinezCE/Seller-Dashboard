import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes } from 'react-router-dom'
import { renderWithProviders } from '../../../test/renderWithProviders'
import { httpClient } from '../../../shared/api/httpClient'
import { PendingQuestionsPage } from './PendingQuestionsPage'

function renderPendingAt(route: string) {
  return renderWithProviders(
    <Routes>
      <Route path="/questions" element={<PendingQuestionsPage />} />
      <Route path="/orders/:id" element={<div>Detalle de orden</div>} />
    </Routes>,
    { route },
  )
}

const criticalQuestion = {
  id: 'question-1',
  orderId: 'order-1',
  orderItemId: null,
  orderItemTitle: null,
  buyerName: 'Juana Pérez',
  text: 'No llegó mi pedido, quiero el reembolso',
  answer: null,
  status: 'OPEN',
  createdAt: '2026-12-01T12:00:00Z',
  answeredAt: null,
  score: 80,
  level: 'CRITICAL',
  breakdown: { waiting: 20, orderValue: 20, complaintKeyword: 30, orderStatus: 10 },
}

describe('PendingQuestionsPage', () => {
  beforeEach(() => {
    sessionStorage.setItem('seller-dashboard.accessToken', 'fake-jwt')
  })

  afterEach(() => {
    vi.restoreAllMocks()
    sessionStorage.clear()
  })

  it('renders the pending questions queue ordered by priority', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { questions: [criticalQuestion], page: 0, size: 50, total: 1 },
    } as never)

    renderPendingAt('/questions')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    // The priority badge now shows only the level; the numeric score moved
    // to an accessible tooltip (title) instead of being printed inline.
    expect(screen.getAllByText('Crítica').length).toBeGreaterThan(0)
    expect(screen.queryByText('Crítica (80)')).not.toBeInTheDocument()
    expect(screen.getAllByTitle('Puntaje: 80').length).toBeGreaterThan(0)
    expect(screen.getAllByText('No llegó mi pedido, quiero el reembolso').length).toBeGreaterThan(0)
  })

  it('shows an empty state when there are no pending questions', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { questions: [], page: 0, size: 50, total: 0 },
    } as never)

    renderPendingAt('/questions')

    await waitFor(() => expect(screen.getByText('No hay preguntas pendientes.')).toBeInTheDocument())
  })

  it('shows an error state with retry on failure', async () => {
    vi.spyOn(httpClient, 'get').mockRejectedValueOnce(new Error('network error'))

    renderPendingAt('/questions')

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('No se pudieron cargar las preguntas pendientes.')
  })

  it('makes the whole row/card clickable (stretched link), navigating to the order detail anchored to the question', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { questions: [criticalQuestion], page: 0, size: 50, total: 1 },
    } as never)
    const user = userEvent.setup()

    renderPendingAt('/questions')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    // The order code is now plain text (not a link), so links are nested
    // inside neither it nor each other; the buyer name carries the stretched link.
    expect(screen.queryByRole('link', { name: 'ORDER-1' })).not.toBeInTheDocument()
    const links = screen.getAllByRole('link', { name: 'Juana Pérez' })
    expect(links[0]).toHaveAttribute('href', '/orders/order-1#question-question-1')

    await user.click(links[0])

    await waitFor(() => expect(screen.getByText('Detalle de orden')).toBeInTheDocument())
  })

  it('paginates forward using the page index', async () => {
    const getSpy = vi
      .spyOn(httpClient, 'get')
      .mockResolvedValueOnce({ data: { questions: [criticalQuestion], page: 0, size: 10, total: 25 } } as never)
      .mockResolvedValueOnce({ data: { questions: [criticalQuestion], page: 1, size: 10, total: 25 } } as never)
    const user = userEvent.setup()

    renderPendingAt('/questions')

    const nextButton = await screen.findByRole('button', { name: 'Siguiente' })
    expect(nextButton).toBeEnabled()

    await user.click(nextButton)

    await waitFor(() =>
      expect(getSpy).toHaveBeenLastCalledWith('/api/questions', {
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

    renderPendingAt('/questions')

    const nextButton = await screen.findByRole('button', { name: 'Siguiente' })
    scrollToSpy.mockClear()

    await user.click(nextButton)

    await waitFor(() => expect(scrollToSpy).toHaveBeenCalledWith({ top: 0, behavior: 'smooth' }))
  })

  it('shows "Página X de Y", disabling Anterior/Siguiente at the extremes', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { questions: [criticalQuestion], page: 0, size: 10, total: 25 },
    } as never)

    renderPendingAt('/questions')

    await waitFor(() => expect(screen.getByText('Página 1 de 3')).toBeInTheDocument())
    expect(screen.getByRole('button', { name: 'Anterior' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Siguiente' })).toBeEnabled()
  })

  it('reads ?urgentOnly=true from the URL and forwards it to the API', async () => {
    const getSpy = vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { questions: [criticalQuestion], page: 0, size: 10, total: 1 },
    } as never)

    renderPendingAt('/questions?urgentOnly=true')

    await waitFor(() =>
      expect(getSpy).toHaveBeenCalledWith('/api/questions', {
        params: expect.objectContaining({ urgentOnly: true }),
      }),
    )
  })

  it('shows an urgent-specific empty state when filtered and there are no results', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { questions: [], page: 0, size: 10, total: 0 },
    } as never)

    renderPendingAt('/questions?urgentOnly=true')

    await waitFor(() => expect(screen.getByText('No hay preguntas urgentes pendientes.')).toBeInTheDocument())
  })
})
