import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import { OrderItemsTable } from './OrderItemsTable'
import type { OrderItem } from '../types/orders.dto'

const items: OrderItem[] = [
  { id: 'item-1', productId: 'product-1', productTitle: 'Zapatillas running', quantity: 2, unitPriceArs: 25000 },
]

describe('OrderItemsTable', () => {
  it('right-aligns the numeric columns (quantity, unit price, subtotal)', () => {
    render(<OrderItemsTable items={items} />)

    const quantityCell = screen.getByText('2')
    const unitPriceCell = screen.getByText('$ 25.000,00')
    const subtotalCell = screen.getByText('$ 50.000,00')

    expect(quantityCell).toHaveClass('text-right')
    expect(unitPriceCell).toHaveClass('text-right')
    expect(subtotalCell).toHaveClass('text-right')
  })

  it('right-aligns the numeric column headers', () => {
    render(<OrderItemsTable items={items} />)

    expect(screen.getByText('Cantidad')).toHaveClass('text-right')
    expect(screen.getByText('Precio unitario')).toHaveClass('text-right')
    expect(screen.getByText('Subtotal')).toHaveClass('text-right')
    expect(screen.getByText('Producto')).not.toHaveClass('text-right')
  })
})
