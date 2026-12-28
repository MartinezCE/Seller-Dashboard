import { describe, it, expect, vi, afterEach } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { httpClient } from '../../../shared/api/httpClient'
import { renderWithProviders } from '../../../test/renderWithProviders'
import { OrderStatusActions } from './OrderStatusActions'

const ORDER_ID = '3f2a9b10-1111-2222-3333-444455556666'

describe('OrderStatusActions', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('executes a non-destructive transition directly, without a confirmation dialog', async () => {
    const patchSpy = vi.spyOn(httpClient, 'patch').mockResolvedValue({
      data: { id: ORDER_ID, status: 'PAID', version: 2 },
    } as never)
    const user = userEvent.setup()

    renderWithProviders(<OrderStatusActions orderId={ORDER_ID} currentStatus="CREATED" />)

    const payButton = screen.getByRole('button', { name: 'Marcar como Pagada' })
    expect(payButton.className).toContain('bg-blue-700')

    await user.click(payButton)

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await waitFor(() => expect(patchSpy).toHaveBeenCalledWith(`/api/orders/${ORDER_ID}/status`, { status: 'PAID' }))

    const cancelButton = screen.getByRole('button', { name: 'Marcar como Cancelada' })
    expect(cancelButton.className).toContain('text-red-700')
  })

  it('shows a specific confirmation dialog for CANCELLED, with order code and no-undo warning', async () => {
    const user = userEvent.setup()
    renderWithProviders(<OrderStatusActions orderId={ORDER_ID} currentStatus="CREATED" />)

    await user.click(screen.getByRole('button', { name: 'Marcar como Cancelada' }))

    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByText(/3F2A9B10/)).toBeInTheDocument()
    expect(within(dialog).getByText(/no se puede deshacer/i)).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Cancelar orden' })).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Volver' })).toBeInTheDocument()
  })

  it('shows a specific confirmation dialog for RETURNED, with order code and no-undo warning', async () => {
    const user = userEvent.setup()
    renderWithProviders(<OrderStatusActions orderId={ORDER_ID} currentStatus="DELIVERED" />)

    await user.click(screen.getByRole('button', { name: 'Marcar como Devuelta' }))

    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByText(/3F2A9B10/)).toBeInTheDocument()
    expect(within(dialog).getByText(/no se puede deshacer/i)).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Marcar como devuelta' })).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Volver' })).toBeInTheDocument()
  })

  it('dismisses the confirmation dialog without calling the API when "Volver" is clicked', async () => {
    const patchSpy = vi.spyOn(httpClient, 'patch')
    const user = userEvent.setup()
    renderWithProviders(<OrderStatusActions orderId={ORDER_ID} currentStatus="CREATED" />)

    await user.click(screen.getByRole('button', { name: 'Marcar como Cancelada' }))
    await user.click(screen.getByRole('button', { name: 'Volver' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(patchSpy).not.toHaveBeenCalled()
  })

  it('calls the API only after confirming a destructive transition', async () => {
    const patchSpy = vi.spyOn(httpClient, 'patch').mockResolvedValue({
      data: { id: ORDER_ID, status: 'CANCELLED', version: 2 },
    } as never)
    const user = userEvent.setup()
    renderWithProviders(<OrderStatusActions orderId={ORDER_ID} currentStatus="CREATED" />)

    await user.click(screen.getByRole('button', { name: 'Marcar como Cancelada' }))
    await user.click(screen.getByRole('button', { name: 'Cancelar orden' }))

    await waitFor(() =>
      expect(patchSpy).toHaveBeenCalledWith(`/api/orders/${ORDER_ID}/status`, { status: 'CANCELLED' }),
    )
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  it('renders nothing when the current status has no next statuses', () => {
    const { container } = renderWithProviders(<OrderStatusActions orderId={ORDER_ID} currentStatus="CANCELLED" />)
    expect(container).toBeEmptyDOMElement()
  })
})
