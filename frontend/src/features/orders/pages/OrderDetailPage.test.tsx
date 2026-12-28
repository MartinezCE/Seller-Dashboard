import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes } from 'react-router-dom'
import { renderWithProviders } from '../../../test/renderWithProviders'
import { httpClient } from '../../../shared/api/httpClient'
import { OrderDetailPage } from './OrderDetailPage'

function renderDetailAt(route: string) {
  return renderWithProviders(
    <Routes>
      <Route path="/orders" element={<div>Listado de órdenes</div>} />
      <Route path="/orders/:id" element={<OrderDetailPage />} />
    </Routes>,
    { route },
  )
}

const paidOrder = {
  id: 'order-1',
  buyerId: 'buyer-1',
  buyerName: 'Juana Pérez',
  buyerEmail: 'juana.perez@example.com',
  status: 'PAID',
  currency: 'ARS',
  totalArs: 15000,
  items: [{ id: 'item-1', productId: 'p1', productTitle: 'Zapatillas', quantity: 1, unitPriceArs: 15000 }],
  version: 0,
  createdAt: '2026-12-01T12:00:00Z',
}

const shippedOrder = {
  ...paidOrder,
  status: 'SHIPPED',
}

/** Mocks GET by URL: the order detail call and its (empty by default) questions call. */
function mockOrderGet(order: typeof paidOrder, questions: unknown[] = []) {
  return vi.spyOn(httpClient, 'get').mockImplementation((url) => {
    if (typeof url === 'string' && url.endsWith('/questions')) {
      return Promise.resolve({ data: questions } as never)
    }
    return Promise.resolve({ data: order } as never)
  })
}

describe('OrderDetailPage', () => {
  beforeEach(() => {
    sessionStorage.setItem('seller-dashboard.accessToken', 'fake-jwt')
  })

  afterEach(() => {
    vi.restoreAllMocks()
    sessionStorage.clear()
  })

  it('renders order detail with items and available status actions', async () => {
    mockOrderGet(paidOrder)

    renderDetailAt('/orders/order-1')

    await waitFor(() => expect(screen.getByText('Juana Pérez')).toBeInTheDocument())
    expect(screen.getByText('juana.perez@example.com')).toBeInTheDocument()
    expect(screen.getByText('N.° de orden ORDER-1')).toBeInTheDocument()
    expect(screen.getByText('Zapatillas')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Marcar como En preparación' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Marcar como Cancelada' })).toBeInTheDocument()
  })

  it('shows an error state with retry when the order fails to load', async () => {
    vi.spyOn(httpClient, 'get').mockRejectedValueOnce(new Error('not found'))

    renderDetailAt('/orders/missing')

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('No se pudo cargar la orden.')
  })

  it('changes status directly for a non-destructive transition', async () => {
    mockOrderGet(paidOrder)
    const patchSpy = vi.spyOn(httpClient, 'patch').mockResolvedValueOnce({
      data: { ...paidOrder, status: 'PREPARING' },
    } as never)
    const user = userEvent.setup()

    renderDetailAt('/orders/order-1')

    await waitFor(() => expect(screen.getByText('Juana Pérez')).toBeInTheDocument())
    await user.click(screen.getByRole('button', { name: 'Marcar como En preparación' }))

    await waitFor(() =>
      expect(patchSpy).toHaveBeenCalledWith('/api/orders/order-1/status', { status: 'PREPARING' }),
    )
  })

  it('requires confirmation before cancelling an order', async () => {
    mockOrderGet(paidOrder)
    const patchSpy = vi.spyOn(httpClient, 'patch').mockResolvedValueOnce({
      data: { ...paidOrder, status: 'CANCELLED' },
    } as never)
    const user = userEvent.setup()

    renderDetailAt('/orders/order-1')

    await waitFor(() => expect(screen.getByText('Juana Pérez')).toBeInTheDocument())
    await user.click(screen.getByRole('button', { name: 'Marcar como Cancelada' }))

    const dialog = await screen.findByRole('dialog')
    expect(dialog).toHaveTextContent('Confirmar: Cancelada')
    expect(dialog).toHaveTextContent('No se puede deshacer')
    expect(patchSpy).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Cancelar orden' }))

    await waitFor(() =>
      expect(patchSpy).toHaveBeenCalledWith('/api/orders/order-1/status', { status: 'CANCELLED' }),
    )
  })

  it('cancelling the confirmation dialog does not call the API', async () => {
    mockOrderGet(paidOrder)
    const patchSpy = vi.spyOn(httpClient, 'patch')
    const user = userEvent.setup()

    renderDetailAt('/orders/order-1')

    await waitFor(() => expect(screen.getByText('Juana Pérez')).toBeInTheDocument())
    await user.click(screen.getByRole('button', { name: 'Marcar como Cancelada' }))

    await screen.findByRole('dialog')
    await user.click(screen.getByRole('button', { name: 'Volver' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(patchSpy).not.toHaveBeenCalled()
  })

  it('shows a conflict error on a 409 response', async () => {
    mockOrderGet(shippedOrder)
    vi.spyOn(httpClient, 'patch').mockRejectedValueOnce({
      isAxiosError: true,
      response: { status: 409 },
    })
    const user = userEvent.setup()

    renderDetailAt('/orders/order-1')

    await waitFor(() => expect(screen.getByText('Juana Pérez')).toBeInTheDocument())
    await user.click(screen.getByRole('button', { name: 'Marcar como Entregada' }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('La orden cambió de estado mientras tanto')
  })

  it('does not render status actions for a terminal state', async () => {
    mockOrderGet({ ...paidOrder, status: 'CANCELLED' })

    renderDetailAt('/orders/order-1')

    await waitFor(() => expect(screen.getByText('Juana Pérez')).toBeInTheDocument())
    expect(screen.queryByRole('button', { name: /Marcar como/ })).not.toBeInTheDocument()
  })

  it('scrolls to and briefly highlights the question referenced by the URL hash', async () => {
    const question = {
      id: 'question-1',
      orderId: 'order-1',
      orderItemId: null,
      orderItemTitle: null,
      buyerName: 'Juana Pérez',
      text: '¿Cuándo llega?',
      answer: null,
      status: 'OPEN',
      createdAt: '2026-12-01T12:00:00Z',
      answeredAt: null,
      score: 10,
      level: 'LOW',
      breakdown: { waiting: 0, orderValue: 0, complaintKeyword: 0, orderStatus: 10 },
    }
    mockOrderGet(paidOrder, [question])
    const scrollIntoViewSpy = vi.fn()
    HTMLElement.prototype.scrollIntoView = scrollIntoViewSpy

    renderDetailAt('/orders/order-1#question-question-1')

    await waitFor(() => expect(screen.getByText('¿Cuándo llega?')).toBeInTheDocument())
    const card = document.getElementById('question-question-1')
    expect(card).not.toBeNull()
    await waitFor(() =>
      expect(scrollIntoViewSpy).toHaveBeenCalledWith({ behavior: 'smooth', block: 'center' }),
    )
    expect(card).toHaveClass('ring-2', 'ring-blue-700')

    await waitFor(() => expect(card).not.toHaveClass('ring-2', 'ring-blue-700'), { timeout: 3000 })
  })
})
