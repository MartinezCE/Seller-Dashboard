import { BrowserRouter } from 'react-router-dom'
import { AppRouter } from './app/AppRouter'
import { QueryProvider } from './app/QueryProvider'
import { AuthProvider } from './features/auth'

function App() {
  return (
    <BrowserRouter>
      <QueryProvider>
        <AuthProvider>
          <AppRouter />
        </AuthProvider>
      </QueryProvider>
    </BrowserRouter>
  )
}

export default App
