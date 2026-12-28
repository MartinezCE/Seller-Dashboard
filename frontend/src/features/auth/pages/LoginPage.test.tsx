import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes } from 'react-router-dom'
import { renderWithProviders } from '../../../test/renderWithProviders'
import { httpClient } from '../../../shared/api/httpClient'
import { LoginPage } from './LoginPage'

function renderLoginAt(route: string) {
  return renderWithProviders(
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/metrics" element={<div>Pantalla de métricas</div>} />
      <Route path="/ops/questions" element={<div>Cola de Ops</div>} />
    </Routes>,
    { route },
  )
}

describe('LoginPage', () => {
  beforeEach(() => {
    sessionStorage.clear()
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('shows the shared "Ingresá a tu cuenta" heading/subtitle and sets the tab title', () => {
    renderLoginAt('/login')

    expect(screen.getByRole('heading', { name: 'Ingresá a tu cuenta' })).toBeInTheDocument()
    expect(screen.getByText('Para vendedores y equipo de operaciones.')).toBeInTheDocument()
    expect(document.title).toBe('Ingresar')
  })

  it('logs a seller in and redirects to metrics', async () => {
    const user = userEvent.setup()
    vi.spyOn(httpClient, 'post').mockResolvedValueOnce({
      data: { accessToken: 'fake-jwt', tokenType: 'Bearer', expiresIn: 3600 },
    } as never)
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { id: '1', email: 'seller@demo.test', role: 'SELLER', sellerId: 'seller-1' },
    } as never)

    renderLoginAt('/login')

    await user.type(screen.getByLabelText('Email'), 'seller@demo.test')
    await user.type(screen.getByLabelText('Contraseña'), 'demo1234')
    await user.click(screen.getByRole('button', { name: 'Ingresar' }))

    await waitFor(() => expect(screen.getByText('Pantalla de métricas')).toBeInTheDocument())
    expect(sessionStorage.getItem('seller-dashboard.accessToken')).toBe('fake-jwt')
  })

  it('redirects an Ops user to the Ops queue', async () => {
    const user = userEvent.setup()
    vi.spyOn(httpClient, 'post').mockResolvedValueOnce({
      data: { accessToken: 'fake-jwt-ops', tokenType: 'Bearer', expiresIn: 3600 },
    } as never)
    vi.spyOn(httpClient, 'get').mockResolvedValueOnce({
      data: { id: '2', email: 'ops@demo.test', role: 'OPS', sellerId: null },
    } as never)

    renderLoginAt('/login')

    await user.type(screen.getByLabelText('Email'), 'ops@demo.test')
    await user.type(screen.getByLabelText('Contraseña'), 'demo1234')
    await user.click(screen.getByRole('button', { name: 'Ingresar' }))

    await waitFor(() => expect(screen.getByText('Cola de Ops')).toBeInTheDocument())
  })

  it('shows "Ingresando…" and disables the submit button while the request is in flight', async () => {
    const user = userEvent.setup()
    let resolvePost!: (value: unknown) => void
    vi.spyOn(httpClient, 'post').mockReturnValueOnce(
      new Promise((resolve) => {
        resolvePost = resolve
      }) as never,
    )

    renderLoginAt('/login')

    await user.type(screen.getByLabelText('Email'), 'seller@demo.test')
    await user.type(screen.getByLabelText('Contraseña'), 'demo1234')
    await user.click(screen.getByRole('button', { name: 'Ingresar' }))

    const loadingButton = await screen.findByRole('button', { name: 'Ingresando…' })
    expect(loadingButton).toBeDisabled()

    resolvePost({ data: { accessToken: 'fake-jwt', tokenType: 'Bearer', expiresIn: 3600 } })
  })

  it('shows an accessible error message on invalid credentials (401)', async () => {
    const user = userEvent.setup()
    vi.spyOn(httpClient, 'post').mockRejectedValueOnce({
      isAxiosError: true,
      response: { status: 401 },
    })

    renderLoginAt('/login')

    await user.type(screen.getByLabelText('Email'), 'seller@demo.test')
    await user.type(screen.getByLabelText('Contraseña'), 'wrong-password')
    await user.click(screen.getByRole('button', { name: 'Ingresar' }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Email o contraseña incorrectos.')
    expect(sessionStorage.getItem('seller-dashboard.accessToken')).toBeNull()
  })

  it('shows a rate limit message on 429', async () => {
    const user = userEvent.setup()
    vi.spyOn(httpClient, 'post').mockRejectedValueOnce({
      isAxiosError: true,
      response: { status: 429 },
    })

    renderLoginAt('/login')

    await user.type(screen.getByLabelText('Email'), 'seller@demo.test')
    await user.type(screen.getByLabelText('Contraseña'), 'demo1234')
    await user.click(screen.getByRole('button', { name: 'Ingresar' }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Demasiados intentos')
  })

  it('toggles the password field between hidden and visible via the eye button', async () => {
    const user = userEvent.setup()
    renderLoginAt('/login')

    const passwordInput = screen.getByLabelText('Contraseña') as HTMLInputElement
    expect(passwordInput.type).toBe('password')

    const toggleButton = screen.getByRole('button', { name: 'Mostrar contraseña' })
    expect(toggleButton).toHaveAttribute('type', 'button')

    await user.click(toggleButton)
    expect(passwordInput.type).toBe('text')
    expect(screen.getByRole('button', { name: 'Ocultar contraseña' })).toBeInTheDocument()

    // Also works via keyboard (Enter), without submitting the form.
    await user.click(screen.getByRole('button', { name: 'Ocultar contraseña' }))
    expect(passwordInput.type).toBe('password')

    screen.getByRole('button', { name: 'Mostrar contraseña' }).focus()
    await user.keyboard('{Enter}')
    expect(passwordInput.type).toBe('text')
  })
})
