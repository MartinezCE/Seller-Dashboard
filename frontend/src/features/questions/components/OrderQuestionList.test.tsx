import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { renderWithProviders } from '../../../test/renderWithProviders'
import { httpClient } from '../../../shared/api/httpClient'
import { OrderQuestionList } from './OrderQuestionList'

const openQuestion = {
  id: 'question-1',
  orderId: 'order-1',
  orderItemId: null,
  orderItemTitle: null,
  buyerName: 'Juana Pérez',
  text: '¿Esto tiene garantía?',
  answer: null,
  status: 'OPEN',
  createdAt: '2026-12-01T12:00:00Z',
  answeredAt: null,
  score: 62,
  level: 'HIGH',
  breakdown: { waiting: 20, orderValue: 10, complaintKeyword: 0, orderStatus: 10 },
}

const resolvedQuestion = {
  ...openQuestion,
  id: 'question-2',
  status: 'RESOLVED',
  answer: 'Sí, 6 meses.',
  answeredAt: '2026-12-02T12:00:00Z',
  score: 5,
  level: 'LOW',
  breakdown: { waiting: 5, orderValue: 0, complaintKeyword: 0, orderStatus: 0 },
}

describe('OrderQuestionList', () => {
  beforeEach(() => {
    sessionStorage.setItem('seller-dashboard.accessToken', 'fake-jwt')
  })

  afterEach(() => {
    vi.restoreAllMocks()
    sessionStorage.clear()
  })

  it('shows an empty state when the order has no questions', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({ data: [] } as never)

    renderWithProviders(<OrderQuestionList orderId="order-1" />)

    await waitFor(() =>
      expect(screen.getByText('Esta orden todavía no tiene preguntas.')).toBeInTheDocument(),
    )
  })

  it('shows an error state with retry on failure', async () => {
    vi.spyOn(httpClient, 'get').mockRejectedValueOnce(new Error('network error'))

    renderWithProviders(<OrderQuestionList orderId="order-1" />)

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('No se pudieron cargar las preguntas.')
  })

  it('renders question text, score breakdown, and an answer form for open questions', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({ data: [openQuestion] } as never)

    renderWithProviders(<OrderQuestionList orderId="order-1" />)

    await waitFor(() => expect(screen.getByText('¿Esto tiene garantía?')).toBeInTheDocument())
    expect(screen.getByText('Prioridad Alta (62)')).toBeInTheDocument()
    expect(screen.getByText('Abierta')).toBeInTheDocument()
    expect(screen.getByLabelText('Responder')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Enviar respuesta' })).toBeInTheDocument()
  })

  it('renders the stored answer and no form for a resolved question', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({ data: [resolvedQuestion] } as never)

    renderWithProviders(<OrderQuestionList orderId="order-1" />)

    await waitFor(() => expect(screen.getByText('Sí, 6 meses.')).toBeInTheDocument())
    expect(screen.getByText('Resuelta')).toBeInTheDocument()
    expect(screen.queryByLabelText('Responder')).not.toBeInTheDocument()
  })

  it('submits an answer, which resolves the question', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({ data: [openQuestion] } as never)
    const postSpy = vi.spyOn(httpClient, 'post').mockResolvedValueOnce({
      data: { ...openQuestion, status: 'RESOLVED', answer: 'Sí, 6 meses.', answeredAt: '2026-12-02T12:00:00Z' },
    } as never)
    const user = userEvent.setup()

    renderWithProviders(<OrderQuestionList orderId="order-1" />)

    await waitFor(() => expect(screen.getByText('¿Esto tiene garantía?')).toBeInTheDocument())
    await user.type(screen.getByLabelText('Responder'), 'Sí, 6 meses.')
    await user.click(screen.getByRole('button', { name: 'Enviar respuesta' }))

    await waitFor(() =>
      expect(postSpy).toHaveBeenCalledWith('/api/questions/question-1/answers', { answer: 'Sí, 6 meses.' }),
    )
    await waitFor(() => expect(screen.getByText('Sí, 6 meses.')).toBeInTheDocument())
  })

  it('resolves a question without answering via "Marcar como resuelta"', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({ data: [openQuestion] } as never)
    const patchSpy = vi.spyOn(httpClient, 'patch').mockResolvedValueOnce({
      data: { ...openQuestion, status: 'RESOLVED' },
    } as never)
    const user = userEvent.setup()

    renderWithProviders(<OrderQuestionList orderId="order-1" />)

    await waitFor(() => expect(screen.getByText('¿Esto tiene garantía?')).toBeInTheDocument())
    await user.click(screen.getByRole('button', { name: 'Marcar como resuelta' }))

    await waitFor(() =>
      expect(patchSpy).toHaveBeenCalledWith('/api/questions/question-1/status', { status: 'RESOLVED' }),
    )
    await waitFor(() => expect(screen.getByText('Resuelta')).toBeInTheDocument())
  })

  it('shows a conflict error when answering an already-resolved question', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({ data: [openQuestion] } as never)
    vi.spyOn(httpClient, 'post').mockRejectedValueOnce({
      isAxiosError: true,
      response: { status: 409 },
    })
    const user = userEvent.setup()

    renderWithProviders(<OrderQuestionList orderId="order-1" />)

    await waitFor(() => expect(screen.getByText('¿Esto tiene garantía?')).toBeInTheDocument())
    await user.type(screen.getByLabelText('Responder'), 'Una respuesta')
    await user.click(screen.getByRole('button', { name: 'Enviar respuesta' }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('La pregunta ya fue resuelta mientras tanto.')
  })
})
