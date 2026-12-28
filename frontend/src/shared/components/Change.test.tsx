import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import { Change } from './Change'

describe('Change', () => {
  it('renders a green up arrow for a positive variation', () => {
    render(<Change value={50} suffix="vs. semana anterior" />)
    const el = screen.getByText(/▲ \+50% vs\. semana anterior/)
    expect(el).toBeInTheDocument()
    expect(el).toHaveClass('text-green-700')
  })

  it('renders a red down arrow for a negative variation', () => {
    render(<Change value={-12.3} suffix="vs. semana anterior" />)
    const el = screen.getByText(/▼ -12,3% vs\. semana anterior/)
    expect(el).toBeInTheDocument()
    expect(el).toHaveClass('text-red-700')
  })

  it('renders a gray equals sign with no color for zero variation', () => {
    render(<Change value={0} suffix="vs. semana anterior" />)
    const el = screen.getByText(/= 0% vs\. semana anterior/)
    expect(el).toBeInTheDocument()
    expect(el).toHaveClass('text-gray-500')
  })

  it('renders a gray dash with no arrow when there is no previous-period value (null)', () => {
    render(<Change value={null} />)
    const el = screen.getByText('—')
    expect(el).toBeInTheDocument()
    expect(el).toHaveClass('text-gray-500')
  })

  it('renders a gray dash with no arrow for undefined', () => {
    render(<Change value={undefined} />)
    expect(screen.getByText('—')).toHaveClass('text-gray-500')
  })

  it('renders a gray dash with no arrow for NaN (never "NaN%")', () => {
    render(<Change value={NaN} />)
    const el = screen.getByText('—')
    expect(el).toBeInTheDocument()
    expect(el).toHaveClass('text-gray-500')
    expect(screen.queryByText(/NaN/)).not.toBeInTheDocument()
  })

  it('accepts a custom empty label', () => {
    render(<Change value={null} emptyLabel="Sin datos de la semana anterior" />)
    expect(screen.getByText('Sin datos de la semana anterior')).toHaveClass('text-gray-500')
  })

  it('accepts a custom suffix', () => {
    render(<Change value={10} suffix="vs. período anterior" />)
    expect(screen.getByText(/▲ \+10% vs\. período anterior/)).toBeInTheDocument()
  })

  it('renders only the arrow and percentage when no suffix is given', () => {
    render(<Change value={10} />)
    expect(screen.getByText('▲ +10%')).toBeInTheDocument()
  })
})
