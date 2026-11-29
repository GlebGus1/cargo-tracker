import { useState } from 'react';
import { Alert, Button, Card, Form, Input, Typography } from 'antd';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';

interface LoginFormValues {
  usernameOrEmail: string;
  password: string;
}

export default function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const from = (location.state as { from?: string } | null)?.from ?? '/';
  const sessionExpired = new URLSearchParams(location.search).get('reason') === 'expired';

  const onSubmit = async (values: LoginFormValues) => {
    setLoading(true);
    setError(null);
    try {
      await login(values.usernameOrEmail, values.password);
      navigate(from, { replace: true });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Не удалось войти');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="auth-page">
      <Card className="auth-card" title="Вход в Cargo Tracker">
        {sessionExpired && (
          <Alert type="warning" showIcon style={{ marginBottom: 16 }}
            message="Сессия истекла" description="Войдите заново, чтобы продолжить работу." />
        )}
        {error && (
          <Alert type="error" showIcon style={{ marginBottom: 16 }} message={error} />
        )}
        <Form<LoginFormValues> layout="vertical" onFinish={onSubmit} requiredMark="optional">
          <Form.Item
            name="usernameOrEmail"
            label="Логин или email"
            rules={[{ required: true, message: 'Введите логин или email' }]}
          >
            <Input placeholder="admin" autoComplete="username" />
          </Form.Item>
          <Form.Item
            name="password"
            label="Пароль"
            rules={[{ required: true, message: 'Введите пароль' }]}
          >
            <Input.Password placeholder="••••••" autoComplete="current-password" />
          </Form.Item>
          <Button type="primary" htmlType="submit" block loading={loading}>
            Войти
          </Button>
        </Form>
        <Typography.Paragraph style={{ marginTop: 16, marginBottom: 0 }}>
          Нет аккаунта? <Link to="/register">Зарегистрироваться</Link>
        </Typography.Paragraph>
        <Typography.Paragraph className="muted" style={{ marginTop: 12 }}>
          Демо-доступ администратора задаётся в application.properties
          (app.admin.username / app.admin.password).
        </Typography.Paragraph>
      </Card>
    </div>
  );
}
