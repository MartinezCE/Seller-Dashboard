import { describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import { Pagination } from './Pagination'

describe('Pagination', () => {
  it('shows "Página X de Y" and enables both buttons in the middle of the range', () => {
    render(
      <Pagination
        page={2}
        totalPages={3}
        hasPreviousPage
        hasNextPage
        onPrevious={vi.fn()}
        onNext={vi.fn()}
      />,
    )

    expect(screen.getByText('Página 2 de 3')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Anterior' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Siguiente' })).toBeEnabled()
  })

  it('disables Anterior on the first page', () => {
    render(
      <Pagination
        page={1}
        totalPages={3}
        hasPreviousPage={false}
        hasNextPage
        onPrevious={vi.fn()}
        onNext={vi.fn()}
      />,
    )

    expect(screen.getByRole('button', { name: 'Anterior' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Siguiente' })).toBeEnabled()
  })

  it('disables Siguiente on the last page', () => {
    render(
      <Pagination
        page={3}
        totalPages={3}
        hasPreviousPage
        hasNextPage={false}
        onPrevious={vi.fn()}
        onNext={vi.fn()}
      />,
    )

    expect(screen.getByRole('button', { name: 'Anterior' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Siguiente' })).toBeDisabled()
  })

  it('no longer renders the "Mostrando A–B de N" range text', () => {
    render(
      <Pagination
        page={1}
        totalPages={1}
        hasPreviousPage={false}
        hasNextPage={false}
        onPrevious={vi.fn()}
        onNext={vi.fn()}
      />,
    )

    expect(screen.queryByText(/Mostrando/)).not.toBeInTheDocument()
  })
})
