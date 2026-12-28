import { afterEach, describe, expect, it } from 'vitest'
import { renderHook } from '@testing-library/react'
import { useDocumentTitle } from './useDocumentTitle'

describe('useDocumentTitle', () => {
  afterEach(() => {
    document.title = ''
  })

  it('sets the tab title to "Section · Panel del vendedor" when a section is given', () => {
    renderHook(() => useDocumentTitle('Métricas'))
    expect(document.title).toBe('Métricas · Panel del vendedor')
  })

  it('falls back to just the app name when no section is given', () => {
    renderHook(() => useDocumentTitle())
    expect(document.title).toBe('Panel del vendedor')
  })

  it('updates the title when the section changes', () => {
    const { rerender } = renderHook(({ section }) => useDocumentTitle(section), {
      initialProps: { section: 'Órdenes' },
    })
    expect(document.title).toBe('Órdenes · Panel del vendedor')

    rerender({ section: 'Preguntas pendientes' })
    expect(document.title).toBe('Preguntas pendientes · Panel del vendedor')
  })
})
