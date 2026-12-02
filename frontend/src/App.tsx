import { lazy, Suspense } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { Spin } from 'antd';
import { useTranslation } from 'react-i18next';
import { AdminRoute } from './auth/AdminRoute';
import { ProtectedRoute } from './auth/ProtectedRoute';
import { AppLayout } from './components/AppLayout';

const LoginPage = lazy(() => import('./pages/LoginPage'));
const RegisterPage = lazy(() => import('./pages/RegisterPage'));
const BatchesPage = lazy(() => import('./pages/BatchesPage'));
const BatchDetailPage = lazy(() => import('./pages/BatchDetailPage'));
const AnalyticsPage = lazy(() => import('./pages/AnalyticsPage'));
const AdminUsersPage = lazy(() => import('./pages/AdminUsersPage'));
const TrackPage = lazy(() => import('./pages/TrackPage'));

function LazyFallback() {
  return (
    <div style={{ padding: 64, textAlign: 'center' }}>
      <Spin size="large" />
    </div>
  );
}

/** Маршруты: открытые страницы входа и трекинга клиента + защищённая область партий. */
export function AppRoutes() {
  const { t } = useTranslation();

  return (
    <Suspense fallback={<LazyFallback />}>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        {/* Публичная страница заказа: токен в URL вместо авторизации. */}
        <Route path="/track/:token" element={<TrackPage />} />
        <Route
          element={
            <ProtectedRoute>
              <AppLayout />
            </ProtectedRoute>
          }
        >
          <Route path="/" element={<BatchesPage />} />
          <Route path="/batches/:batchId" element={<BatchDetailPage />} />
          <Route path="/analytics" element={<AnalyticsPage />} />
          {/* Админ-панель: доступна только роли ADMIN (проверка и тут, и на бэкенде). */}
          <Route element={<AdminRoute />}>
            <Route path="/admin" element={<Navigate to="/admin/users" replace />} />
            <Route path="/admin/users" element={<AdminUsersPage />} />
          </Route>
        </Route>
        <Route path="*" element={<div style={{ padding: 32 }}>{t('app.notFound')}</div>} />
      </Routes>
    </Suspense>
  );
}
