import { Button, Result } from 'antd';
import { useTranslation } from 'react-i18next';
import { Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from './AuthContext';

/**
 * Вторая ступень допуска: маршрут /admin/** пропускает только роль ADMIN.
 *
 * Настоящую защиту держит бэкенд (`/api/admin/**` требует ROLE_ADMIN), здесь же
 * мы бережём пользователя: вместо пустой таблицы с ошибками 403 он получает
 * понятный экран «этот раздел доступен администратору».
 */
export function AdminRoute() {
  const { user } = useAuth();
  const { t } = useTranslation();
  const navigate = useNavigate();

  if (user?.role === 'ADMIN') {
    return <Outlet />;
  }

  return (
    <Result
      status="403"
      title={t('admin.denied.title')}
      subTitle={t('admin.denied.text')}
      extra={
        <Button type="primary" onClick={() => navigate('/')}>
          {t('admin.denied.back')}
        </Button>
      }
    />
  );
}
