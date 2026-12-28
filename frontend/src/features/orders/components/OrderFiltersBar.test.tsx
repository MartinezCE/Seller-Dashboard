import { describe, expect, it, vi } from 'vitest'
import { screen } from '@testing-library/react'
import { renderWithProviders } from '../../../test/renderWithProviders'
import { OrderFiltersBar } from './OrderFiltersBar'
import type { OrderListFilters } from '../types/orders.dto'

const EMPTY_FILTERS: OrderListFilters = {}

describe('OrderFiltersBar', () => {
  it('renders "Desde"/"Hasta" as native date inputs', () => {
    renderWithProviders(<OrderFiltersBar filters={EMPTY_FILTERS} onChange={vi.fn()} onClear={vi.fn()} />)

    expect(screen.getByLabelText('Desde')).toHaveAttribute('type', 'date')
    expect(screen.getByLabelText('Hasta')).toHaveAttribute('type', 'date')
  })

  // The document locale (`<html lang="es-AR">` in index.html) is what makes
  // these native date inputs render dd/mm/yyyy instead of mm/dd/yyyy; jsdom's
  // synthetic test document doesn't load the real index.html, so that part
  // isn't verifiable here — confirmed instead by previewing the app and
  // checking the "Desde"/"Hasta" pickers in a Chromium-based browser.
})
