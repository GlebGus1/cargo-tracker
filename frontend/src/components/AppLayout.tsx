import { Button, Dropdown, Layout, Menu, Space, Tag, Typography } from 'antd';
import { useTranslation } from 'react-i18next';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { LanguageSwitcher } from './LanguageSwitcher';
import { PlanBadge } from './PlanBadge';
import { usePlanGate } from './plan/PlanGateProvider';

const { Header, Content, Footer } = Layout;

/** Пункты меню -> маршрут. Отдельный объект держит карту в одном месте. */
const PATH_BY_MENU_KEY: Record<string, string> = {
  batches: '/',
  analytics: '/analytics',
  admin: '/admin/users',
};

/** Общая «рамка» приложения: шапка с пользователем, языком и меню + содержимое страницы. */
export function AppLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const { t } = useTranslation();
  const { openProModal } = usePlanGate();

  const isAdmin = user?.role === 'ADMIN';
  const selectedKey =
    location.pathname.startsWith('/admin')
      ? 'admin'
      : location.pathname.startsWith('/analytics')
        ? 'analytics'
        : 'batches';

  const menuItems = [
    { key: 'batches', label: t('app.menu.batches') },
    { key: 'analytics', label: t('app.menu.analytics') },
    // Пункт «Администрирование» видим только администратору. Полной секретности
    // это не даёт (её обеспечивает бэкенд: /api/admin/** требует ROLE_ADMIN),
    // но обычный пользователь не видит кнопок, которые ему не работают.
    ...(isAdmin ? [{ key: 'admin', label: t('app.menu.admin') }] : []),
  ];

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          paddingInline: 24,
          gap: 12,
          flexWrap: 'wrap',
        }}
      >
        <Space size="middle">
          <Typography.Text strong style={{ color: '#fff', fontSize: 17 }}>
            {t('app.title')}
          </Typography.Text>
          <Menu
            theme="dark"
            mode="horizontal"
            selectedKeys={[selectedKey]}
            style={{ minWidth: 260 }}
            items={menuItems}
            onClick={({ key }) => navigate(PATH_BY_MENU_KEY[key] ?? '/')}
          />
        </Space>
        <Space>
          {user ? (
            <PlanBadge user={user} onUpgradeClick={openProModal} />
          ) : null}
          <LanguageSwitcher />
          {user && (
            <Dropdown
              menu={{
                items: [
                  { key: 'email', label: user.email, disabled: true },
                  { key: 'logout', label: t('app.logout'), onClick: logout },
                ],
              }}
            >
              <Button type="text" style={{ color: '#fff' }}>
                {user.username} <Tag color={isAdmin ? 'gold' : 'blue'}>{user.role}</Tag>
              </Button>
            </Dropdown>
          )}
        </Space>
      </Header>
      <Content style={{ padding: 24, maxWidth: 1400, width: '100%', margin: '0 auto' }}>
        <Outlet />
      </Content>
      <Footer style={{ textAlign: 'center', color: '#8c8c8c' }}>{t('app.footer')}</Footer>
    </Layout>
  );
}
