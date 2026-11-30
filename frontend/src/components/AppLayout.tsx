import { Button, Dropdown, Layout, Menu, Space, Tag, Typography } from 'antd';
import { useTranslation } from 'react-i18next';
import { Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { LanguageSwitcher } from './LanguageSwitcher';

const { Header, Content, Footer } = Layout;

/** Общая «рамка» приложения: шапка с пользователем, языком и меню + содержимое страницы. */
export function AppLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const { t } = useTranslation();

  const selectedKey = 'batches';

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
            style={{ minWidth: 220 }}
            items={[{ key: 'batches', label: t('app.menu.batches') }]}
            onClick={() => navigate('/')}
          />
        </Space>
        <Space>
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
                {user.username} <Tag color={user.role === 'ADMIN' ? 'gold' : 'blue'}>{user.role}</Tag>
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
