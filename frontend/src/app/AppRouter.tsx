import { Navigate, Route, Routes } from 'react-router-dom'
import { LoginPage } from '../features/auth'
import { OrderDetailPage, OrderListPage } from '../features/orders'
import { PendingQuestionsPage } from '../features/questions'
import { MetricsPage } from '../features/metrics'
import { OpsQuestionsPage, SellersHealthPage } from '../features/ops'
import { AppLayout } from './AppLayout'
import { HomeRedirect } from './HomeRedirect'
import { ProtectedRoute } from './ProtectedRoute'

export function AppRouter() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route
        path="/"
        element={
          <ProtectedRoute>
            <HomeRedirect />
          </ProtectedRoute>
        }
      />
      <Route
        path="/orders"
        element={
          <ProtectedRoute allowedRoles={['SELLER']}>
            <AppLayout>
              <OrderListPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/orders/:id"
        element={
          <ProtectedRoute allowedRoles={['SELLER']}>
            <AppLayout>
              <OrderDetailPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/questions"
        element={
          <ProtectedRoute allowedRoles={['SELLER']}>
            <AppLayout>
              <PendingQuestionsPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/metrics"
        element={
          <ProtectedRoute allowedRoles={['SELLER']}>
            <AppLayout>
              <MetricsPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/ops/questions"
        element={
          <ProtectedRoute allowedRoles={['OPS']}>
            <AppLayout>
              <OpsQuestionsPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/ops/sellers"
        element={
          <ProtectedRoute allowedRoles={['OPS']}>
            <AppLayout>
              <SellersHealthPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
