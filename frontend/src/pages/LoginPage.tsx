import { useState } from 'react';
import { Alert, Button, Card, Form, Input, Typography } from 'antd';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { LanguageSwitcher } from '../components/LanguageSwitcher';

interface LoginFormValues {
  usernameOrEmail: string;
  password: string;
}

export default function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const { t } = useTranslation();
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const from = (location.state as { from?: string } | null)?.from ?? '/';
  const reason = new URLSearchParams(location.search).get('reason');
  const sessionExpired = reason === 'expired';
  // Нас выгнали на /login с кодом ACCOUNT_BLOCKED: сессию сняли не из-за срока
  // токена, а потому что учётку заблокировал администратор — так и говорим.
  const blockedAccount = reason === 'blocked';

  const onSubmit = async (values: LoginFormValues) => {
    setLoading(true);
    setError(null);
    try {
      await login(values.usernameOrEmail, values.password);
      navigate(from, { replace: true });
    } catch (err) {
      setError(err instanceof Error ? err.message : t('auth.login.errorFallback'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="auth-page">
      <div className="auth-lang-switch">
        <LanguageSwitcher onDark={false} />
      </div>
      <Card className="auth-card" title={t('auth.login.title')}>
        {sessionExpired && (
          <Alert type="warning" showIcon style={{ marginBottom: 16 }}
            message={t('auth.login.expiredTitle')} description={t('auth.login.expiredText')} />
        )}
        {blockedAccount && (
          <Alert type="error" showIcon style={{ marginBottom: 16 }}
            message={t('auth.login.blockedTitle')} description={t('auth.login.blockedText')} />
        )}
        {error && (
          <Alert type="error" showIcon style={{ marginBottom: 16 }} message={error} />
        )}
        <Form<LoginFormValues> layout="vertical" onFinish={onSubmit} requiredMark="optional">
          <Form.Item
            name="usernameOrEmail"
            label={t('auth.login.usernameOrEmail')}
            rules={[{ required: true, message: t('validation.usernameRequired') }]}
          >
            <Input placeholder="admin" autoComplete="username" />
          </Form.Item>
          <Form.Item
            name="password"
            label={t('auth.login.password')}
            rules={[{ required: true, message: t('validation.passwordRequired') }]}
          >
            <Input.Password placeholder="••••••" autoComplete="current-password" />
          </Form.Item>
          <Button type="primary" htmlType="submit" block loading={loading}>
            {t('auth.login.submit')}
          </Button>
        </Form>
        <Typography.Paragraph style={{ marginTop: 16, marginBottom: 0 }}>
          {t('auth.login.noAccount')} <Link to="/register">{t('auth.login.registerLink')}</Link>
        </Typography.Paragraph>
        <Typography.Paragraph className="muted" style={{ marginTop: 12 }}>
          {t('auth.login.hint')}
        </Typography.Paragraph>
      </Card>
    </div>
  );
}
