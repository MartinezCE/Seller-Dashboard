import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes } from 'react-router-dom'
import { renderWithProviders } from '../../../test/renderWithProviders'
import { httpClient } from '../../../shared/api/httpClient'
import { OrderListPage } from './OrderListPage'

function renderOrdersAt(route: string) {
  return renderWithProviders(
    <Routes>
      <Route path="/orders" element={<OrderListPage />} />
      <Route path="/orders/:id" element={<div>Detalle de orden</div>} />
    </Routes>,
    { route },
  )
}

const sampleOrder = {
  id: 'order-1',
  buyerId: 'buyer-1',
  buyerName: 'Juana Pérez',
  buyerEmail: 'juana.perez@example.com',
  status: 'PAID',
  currency: 'ARS',
  totalArs: 15000,
  itemCount: 2,
  createdAt: '2026-12-01T12:00:00Z',
  hasOpenQuestions: false,
}

const anotherOrder = {
  id: 'order-2',
  buyerId: 'buyer-2',
  buyerName: 'Marcos Ruiz',
  buyerEmail: 'marcos.ruiz@example.com',
  status: 'CREATED',
  currency: 'ARS',
  totalArs: 9000,
  itemCount: 1,
  createdAt: '2026-12-02T12:00:00Z',
  hasOpenQuestions: false,
}

describe('OrderListPage', () => {
  beforeEach(() => {
    sessionStorage.setItem('seller-dashboard.accessToken', 'fake-jwt')
  })

  afterEach(() => {
    vi.restoreAllMocks()
    sessionStorage.clear()
  })

  it('renders the order list on success', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { orders: [sampleOrder], nextCursor: null },
    } as never)

    renderOrdersAt('/orders')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    const table = within(screen.getByRole('table'))
    // The Email column was removed from the order list table (Hito H):
    // buyer email is no longer shown here (it's still available in the
    // order detail page).
    expect(table.queryByText('juana.perez@example.com')).not.toBeInTheDocument()
    expect(table.getByText('ORDER-1')).toBeInTheDocument()
    const row = table.getByText('Juana Pérez').closest('tr')
    expect(row).not.toBeNull()
    expect(row && Array.from(row.querySelectorAll('span')).some((el) => el.textContent === 'Pagada')).toBe(
      true,
    )
  })

  it('makes the whole row clickable via a stretched link to the order detail', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { orders: [sampleOrder], nextCursor: null },
    } as never)

    renderOrdersAt('/orders')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    const table = within(screen.getByRole('table'))
    const buyerLink = table.getByRole('link', { name: 'Juana Pérez' })
    expect(buyerLink).toHaveAttribute('href', '/orders/order-1')
    // The buyer name itself renders as plain text, not a blue link (the
    // whole row is now the clickable affordance via the stretched link).
    expect(buyerLink.className).not.toContain('text-blue-700')
  })

  it('shows an open-question icon next to the buyer name only when hasOpenQuestions is true', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: {
        orders: [
          { ...sampleOrder, hasOpenQuestions: true },
          { ...anotherOrder, hasOpenQuestions: false },
        ],
        nextCursor: null,
      },
    } as never)

    renderOrdersAt('/orders')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    const table = within(screen.getByRole('table'))
    const flaggedRow = table.getByText('Juana Pérez').closest('tr')
    const unflaggedRow = table.getByText('Marcos Ruiz').closest('tr')
    expect(flaggedRow && within(flaggedRow).getByRole('img', { hidden: true })).toBeTruthy()
    expect(unflaggedRow && within(unflaggedRow).queryByRole('img', { hidden: true })).toBeNull()
  })

  it('shows an empty state when there are no orders for the filters', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { orders: [], nextCursor: null },
    } as never)

    renderOrdersAt('/orders')

    await waitFor(() =>
      expect(screen.getByText('No hay órdenes para los filtros seleccionados.')).toBeInTheDocument(),
    )
  })

  it('shows an error state with a retry action on failure', async () => {
    vi.spyOn(httpClient, 'get').mockRejectedValueOnce(new Error('network error'))

    renderOrdersAt('/orders')

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('No se pudieron cargar las órdenes.')
    expect(screen.getByRole('button', { name: 'Reintentar' })).toBeInTheDocument()
  })

  it('reflects the status filter in the URL and refetches', async () => {
    const getSpy = vi
      .spyOn(httpClient, 'get')
      .mockResolvedValue({ data: { orders: [sampleOrder], nextCursor: null } } as never)
    const user = userEvent.setup()

    renderOrdersAt('/orders')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))

    await user.selectOptions(screen.getByLabelText('Estado'), 'PAID')

    await waitFor(() =>
      expect(getSpy).toHaveBeenLastCalledWith('/api/orders', {
        params: expect.objectContaining({ status: 'PAID' }),
      }),
    )
  })

  it('searches by buyer name, firing a single debounced request after typing', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const getSpy = vi
      .spyOn(httpClient, 'get')
      .mockResolvedValue({ data: { orders: [sampleOrder], nextCursor: null } } as never)
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })

    renderOrdersAt('/orders')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    const callsBeforeTyping = getSpy.mock.calls.length

    await user.type(screen.getByLabelText('Comprador u orden'), 'Juana')

    // While still inside the debounce window, no extra request should fire.
    expect(getSpy).toHaveBeenCalledTimes(callsBeforeTyping)

    await vi.advanceTimersByTimeAsync(400)

    await waitFor(() =>
      expect(getSpy).toHaveBeenLastCalledWith('/api/orders', {
        params: expect.objectContaining({ buyer: 'Juana' }),
      }),
    )
    // Exactly one additional call despite five keystrokes.
    expect(getSpy.mock.calls.length).toBe(callsBeforeTyping + 1)

    vi.useRealTimers()
  })

  it('updates the visible table rows to match the buyer search results', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    // Mocked by URL/params (not call order): an unrelated request such as
    // AuthProvider's /api/me must never consume an /api/orders response slot.
    const getSpy = vi.spyOn(httpClient, 'get').mockImplementation((url, config) => {
      if (url === '/api/orders') {
        const buyer = (config as { params?: { buyer?: string } } | undefined)?.params?.buyer
        const orders = buyer === 'Marcos' ? [anotherOrder] : [sampleOrder, anotherOrder]
        return Promise.resolve({ data: { orders, nextCursor: null } } as never)
      }
      return Promise.resolve({ data: {} } as never)
    })
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })

    renderOrdersAt('/orders')

    // Both buyers are visible before any search.
    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    expect(screen.getAllByText('Marcos Ruiz').length).toBeGreaterThan(0)

    await user.type(screen.getByLabelText('Comprador u orden'), 'Marcos')
    await vi.advanceTimersByTimeAsync(400)

    await waitFor(() =>
      expect(getSpy).toHaveBeenLastCalledWith('/api/orders', {
        params: expect.objectContaining({ buyer: 'Marcos' }),
      }),
    )

    // The table must reflect the filtered response: the non-matching buyer's
    // row disappears and only the matching one remains.
    await waitFor(() => expect(screen.queryByText('Juana Pérez')).not.toBeInTheDocument())
    expect(screen.getAllByText('Marcos Ruiz').length).toBeGreaterThan(0)

    vi.useRealTimers()
  })

  it('searches by buyer email', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const getSpy = vi
      .spyOn(httpClient, 'get')
      .mockResolvedValue({ data: { orders: [sampleOrder], nextCursor: null } } as never)
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })

    renderOrdersAt('/orders')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))

    await user.type(screen.getByLabelText('Comprador u orden'), 'juana@example.com')
    await vi.advanceTimersByTimeAsync(400)

    await waitFor(() =>
      expect(getSpy).toHaveBeenLastCalledWith('/api/orders', {
        params: expect.objectContaining({ buyer: 'juana@example.com' }),
      }),
    )

    vi.useRealTimers()
  })

  it('searches by order code (prefix of the order id shown in the table)', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const getSpy = vi
      .spyOn(httpClient, 'get')
      .mockResolvedValue({ data: { orders: [sampleOrder], nextCursor: null } } as never)
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })

    renderOrdersAt('/orders')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    // The short order code rendered in the table is the id's first 8 chars, uppercased.
    expect(screen.getAllByText('ORDER-1').length).toBeGreaterThan(0)

    await user.type(screen.getByLabelText('Comprador u orden'), 'ORDER-1')
    await vi.advanceTimersByTimeAsync(400)

    await waitFor(() =>
      expect(getSpy).toHaveBeenLastCalledWith('/api/orders', {
        params: expect.objectContaining({ buyer: 'ORDER-1' }),
      }),
    )

    vi.useRealTimers()
  })

  it('clears all filters and the URL when "Limpiar filtros" is clicked, restoring the full table', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const getSpy = vi.spyOn(httpClient, 'get').mockImplementation((url, config) => {
      if (url === '/api/orders') {
        const params = (config as { params?: { buyer?: string; status?: string } } | undefined)?.params
        const matchesBuyer = !params?.buyer || params.buyer === 'Juana'
        const matchesStatus = !params?.status || params.status === 'PAID'
        const orders = matchesBuyer && matchesStatus && (params?.buyer || params?.status)
          ? [sampleOrder]
          : [sampleOrder, anotherOrder]
        return Promise.resolve({ data: { orders, nextCursor: null } } as never)
      }
      return Promise.resolve({ data: {} } as never)
    })
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })

    renderOrdersAt('/orders')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    expect(screen.getAllByText('Marcos Ruiz').length).toBeGreaterThan(0)

    await user.selectOptions(screen.getByLabelText('Estado'), 'PAID')
    await user.type(screen.getByLabelText('Comprador u orden'), 'Juana')
    await vi.advanceTimersByTimeAsync(400)

    // Filtered: only the matching buyer's row remains.
    await waitFor(() => expect(screen.queryByText('Marcos Ruiz')).not.toBeInTheDocument())
    expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0)

    const clearButton = await screen.findByRole('button', { name: 'Limpiar filtros' })
    await waitFor(() => expect(clearButton).toBeEnabled())

    await user.click(clearButton)

    expect(screen.getByLabelText('Comprador u orden')).toHaveValue('')
    expect(screen.getByLabelText('Estado')).toHaveValue('')
    expect(clearButton).toBeDisabled()

    // The full, unfiltered list is visible again (not just an empty URL).
    await waitFor(() => expect(screen.getAllByText('Marcos Ruiz').length).toBeGreaterThan(0))
    expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0)
    expect(getSpy).toHaveBeenLastCalledWith(
      '/api/orders',
      expect.objectContaining({ params: expect.not.objectContaining({ buyer: expect.anything() }) }),
    )

    vi.useRealTimers()
  })

  it('restores the full table when the buyer search text is cleared back to empty', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    vi.spyOn(httpClient, 'get').mockImplementation((url, config) => {
      if (url === '/api/orders') {
        const buyer = (config as { params?: { buyer?: string } } | undefined)?.params?.buyer
        const orders = buyer === 'Juana' ? [sampleOrder] : [sampleOrder, anotherOrder]
        return Promise.resolve({ data: { orders, nextCursor: null } } as never)
      }
      return Promise.resolve({ data: {} } as never)
    })
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })

    renderOrdersAt('/orders')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    expect(screen.getAllByText('Marcos Ruiz').length).toBeGreaterThan(0)

    const buyerInput = screen.getByLabelText('Comprador u orden')
    await user.type(buyerInput, 'Juana')
    await vi.advanceTimersByTimeAsync(400)

    await waitFor(() => expect(screen.queryByText('Marcos Ruiz')).not.toBeInTheDocument())

    await user.clear(buyerInput)
    await vi.advanceTimersByTimeAsync(400)

    await waitFor(() => expect(screen.getAllByText('Marcos Ruiz').length).toBeGreaterThan(0))
    expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0)

    vi.useRealTimers()
  })

  it('marks filled filter controls with the blue-700/blue-50 style and keeps it after blur and reload', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValue({
      data: { orders: [sampleOrder], nextCursor: null },
    } as never)
    const user = userEvent.setup()

    renderOrdersAt('/orders?status=PAID&buyer=Juana')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))

    const statusSelect = screen.getByLabelText('Estado')
    const buyerInput = screen.getByLabelText('Comprador u orden')
    const fromInput = screen.getByLabelText('Desde')

    // Filled on initial render from the URL (i.e. "after a reload"), not just after interaction.
    expect(statusSelect.className).toContain('border-blue-700')
    expect(statusSelect.className).toContain('bg-blue-50')
    expect(buyerInput.className).toContain('border-blue-700')
    expect(buyerInput.className).toContain('bg-blue-50')
    // Empty control: no filled styling.
    expect(fromInput.className).not.toContain('border-blue-700')
    expect(fromInput.className).not.toContain('bg-blue-50')

    // Still filled after losing focus (not just a focus-only highlight).
    buyerInput.focus()
    await user.tab()
    expect(document.activeElement).not.toBe(buyerInput)
    expect(buyerInput.className).toContain('border-blue-700')
    expect(buyerInput.className).toContain('bg-blue-50')

    // The keyboard focus ring is a separate utility from the filled style, so
    // it remains visible/distinct regardless of whether the control is filled.
    expect(buyerInput.className).toContain('focus-visible:ring-2')
    expect(buyerInput.className).toContain('focus-visible:ring-blue-700')
  })

  it('paginates forward using the returned cursor', async () => {
    const getSpy = vi
      .spyOn(httpClient, 'get')
      .mockResolvedValueOnce({ data: { orders: [sampleOrder], nextCursor: 'abc123' } } as never)
      .mockResolvedValueOnce({ data: { orders: [sampleOrder], nextCursor: null } } as never)
    const user = userEvent.setup()

    renderOrdersAt('/orders')

    const nextButton = await screen.findByRole('button', { name: 'Siguiente' })
    expect(nextButton).toBeEnabled()

    await user.click(nextButton)

    await waitFor(() =>
      expect(getSpy).toHaveBeenLastCalledWith('/api/orders', {
        params: expect.objectContaining({ cursor: 'abc123' }),
      }),
    )
  })

  it('scrolls back to the top when paging forward', async () => {
    vi.spyOn(httpClient, 'get')
      .mockResolvedValueOnce({ data: { orders: [sampleOrder], nextCursor: 'abc123' } } as never)
      .mockResolvedValueOnce({ data: { orders: [sampleOrder], nextCursor: null } } as never)
    const scrollToSpy = vi.spyOn(window, 'scrollTo').mockImplementation(() => { })
    const user = userEvent.setup()

    renderOrdersAt('/orders')

    const nextButton = await screen.findByRole('button', { name: 'Siguiente' })
    scrollToSpy.mockClear()

    await user.click(nextButton)

    await waitFor(() => expect(scrollToSpy).toHaveBeenCalledWith({ top: 0, behavior: 'smooth' }))
  })

  it('shows "Página X de Y" based on totalCount, disabling Anterior on the first page', async () => {
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { orders: [sampleOrder, anotherOrder], nextCursor: 'cursor-2', totalCount: 45 },
    } as never)

    renderOrdersAt('/orders')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    // Fixed page size of 10, so a totalCount of 45 spans 5 pages.
    expect(screen.getByText('Página 1 de 5')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Anterior' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Siguiente' })).toBeEnabled()
  })

  it('sends the fixed page size of 10 to the API', async () => {
    const getSpy = vi
      .spyOn(httpClient, 'get')
      .mockResolvedValueOnce({ data: { orders: [sampleOrder], nextCursor: null, totalCount: 1 } } as never)

    renderOrdersAt('/orders')

    await waitFor(() => expect(screen.getAllByText('Juana Pérez').length).toBeGreaterThan(0))
    expect(getSpy).toHaveBeenCalledWith('/api/orders', { params: expect.objectContaining({ size: 10 }) })
  })

  it('updates the page number after paginating forward, and disables Siguiente on the last page', async () => {
    // Fixed page size of 10, so a totalCount of 12 spans exactly 2 pages.
    vi.spyOn(httpClient, 'get').mockImplementation((url, config) => {
      if (url === '/api/orders') {
        const cursor = (config as { params?: { cursor?: string } } | undefined)?.params?.cursor
        return Promise.resolve({
          data: cursor
            ? { orders: [sampleOrder], nextCursor: null, totalCount: 12 }
            : { orders: [sampleOrder, anotherOrder], nextCursor: 'cursor-2', totalCount: 12 },
        } as never)
      }
      return Promise.resolve({ data: {} } as never)
    })
    const user = userEvent.setup()

    renderOrdersAt('/orders')

    await waitFor(() => expect(screen.getByText('Página 1 de 2')).toBeInTheDocument())

    await user.click(screen.getByRole('button', { name: 'Siguiente' }))

    // Wait for the second page's response (nextCursor: null) to settle,
    // rather than just the page number updating from placeholder data.
    await waitFor(() => expect(screen.getByRole('button', { name: 'Siguiente' })).toBeDisabled())
    expect(screen.getByText('Página 2 de 2')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Anterior' })).toBeEnabled()
  })
})
