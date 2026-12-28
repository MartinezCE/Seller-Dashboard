import { useState, type FormEvent } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import axios from 'axios'
import { Button } from '../../../shared/components/Button'
import { FormField } from '../../../shared/components/FormField'
import { EyeIcon, EyeOffIcon } from '../../../shared/components/icons'
import { useDocumentTitle } from '../../../shared/useDocumentTitle'
import { useAuth } from '../hooks/useAuth'
import { postLoginPathForRole } from '../postLoginPath'

function errorMessageFor(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const status = error.response?.status
    if (status === 401) {
      return 'Email o contraseña incorrectos.'
    }
    if (status === 429) {
      return 'Demasiados intentos. Esperá unos minutos y volvé a intentar.'
    }
    if (status === 400) {
      return 'Revisá el email y la contraseña ingresados.'
    }
  }
  return 'No se pudo conectar con el servidor. Intentá de nuevo.'
}

export function LoginPage() {
  useDocumentTitle('Ingresar', '')
  const { login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [isPasswordVisible, setIsPasswordVisible] = useState(false)
  const [isSubmitting, setIsSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)
    setIsSubmitting(true)
    try {
      const user = await login({ email, password })
      const redirectTo =
        (location.state as { from?: string } | null)?.from ?? postLoginPathForRole(user.role)
      navigate(redirectTo, { replace: true })
    } catch (err) {
      setError(errorMessageFor(err))
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-gray-50 px-4">
      <div className="w-full max-w-sm rounded-lg border border-gray-200 bg-white p-6 shadow-sm">
        <h1 className="mb-1 text-xl font-semibold text-gray-900">Ingresá a tu cuenta</h1>
        <p className="mb-6 text-sm text-gray-500">Para vendedores y equipo de operaciones.</p>
        <form className="flex flex-col gap-4" onSubmit={handleSubmit} noValidate>
          <FormField
            label="Email"
            id="email"
            type="email"
            autoComplete="username"
            required
            value={email}
            onChange={(event) => setEmail(event.target.value)}
          />
          <div className="flex flex-col gap-1">
            <label htmlFor="password" className="text-sm font-medium text-gray-900">
              Contraseña
            </label>
            <div className="relative">
              <input
                id="password"
                type={isPasswordVisible ? 'text' : 'password'}
                autoComplete="current-password"
                required
                minLength={8}
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                className="h-10 w-full rounded-lg border border-gray-200 px-3 pr-10 text-sm text-gray-900 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700"
              />
              <button
                type="button"
                onClick={() => setIsPasswordVisible((prev) => !prev)}
                aria-label={isPasswordVisible ? 'Ocultar contraseña' : 'Mostrar contraseña'}
                className="absolute inset-y-0 right-0 flex w-10 items-center justify-center text-gray-500 hover:text-gray-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700 focus-visible:ring-inset"
              >
                {isPasswordVisible ? <EyeOffIcon className="h-5 w-5" /> : <EyeIcon className="h-5 w-5" />}
              </button>
            </div>
          </div>
          {error ? (
            <p role="alert" className="text-sm text-red-700">
              {error}
            </p>
          ) : null}
          <Button type="submit" isLoading={isSubmitting} loadingText="Ingresando…" className="mt-2 w-full">
            Ingresar
          </Button>
        </form>
      </div>
    </div>
  )
}
