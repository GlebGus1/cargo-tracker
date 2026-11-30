import { Spin } from 'antd';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from './AuthContext';

/**
 * Пускаем на страницу только с авторизацией.
 * Иначе редирект на /login, а текущий адрес сохраняем в state —
 * после входа вернёмся именно туда, откуда пришли.
 */
export function ProtectedRoute({ children }: { children: ReactNode }) {
  const { user, checking } = useAuth();
  const location = useLocation();
  const { t } = useTranslation();

  if (checking) {
    return (
      <div style={{ padding: 64, textAlign: 'center' }}>
        <Spin size="large" />
        <div style={{ marginTop: 12, color: '#666' }}>{t('app.checkingSession')}</div>
      </div>
    );
  }

  if (!user) {
    return <Navigate to="/login" state={{ from: location.pathname }} replace />;
  }

  return <>{children}</>;
}
