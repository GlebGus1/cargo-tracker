import { useState } from 'react';
import { Alert, Button, Card, Form, Input, Typography } from 'antd';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { LanguageSwitcher } from '../components/LanguageSwitcher';

interface RegisterFormValues {
  username: string;
  email: string;
  password: string;
  passwordRepeat: string;
}

export default function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const { t } = useTranslation();
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const onSubmit = async (values: RegisterFormValues) => {
    setLoading(true);
    setError(null);
    try {
      await register(values.username, values.email, values.password);
      navigate('/', { replace: true });
    } catch (err) {
      setError(err instanceof Error ? err.message : t('auth.register.errorFallback'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="auth-page">
      <div className="auth-lang-switch">
        <LanguageSwitcher onDark={false} />
      </div>
      <Card className="auth-card" title={t('auth.register.title')}>
        {error && <Alert type="error" showIcon style={{ marginBottom: 16 }} message={error} />}
        <Form<RegisterFormValues> layout="vertical" onFinish={onSubmit} requiredMark="optional">
          <Form.Item
            name="username"
            label={t('auth.register.username')}
            rules={[
              { required: true, message: t('validation.usernameRequired') },
              { min: 3, max: 60, message: t('validation.usernameLength') },
            ]}
          >
            <Input placeholder="ivan" autoComplete="username" />
          </Form.Item>
          <Form.Item
            name="email"
            label={t('auth.register.email')}
            rules={[
              { required: true, message: t('validation.emailRequired') },
              { type: 'email', message: t('validation.emailInvalid') },
            ]}
          >
            <Input placeholder="ivan@mail.ru" autoComplete="email" />
          </Form.Item>
          <Form.Item
            name="password"
            label={t('auth.register.password')}
            rules={[
              { required: true, message: t('validation.passwordRequired') },
              { min: 6, message: t('validation.passwordMin') },
            ]}
          >
            <Input.Password autoComplete="new-password" />
          </Form.Item>
          <Form.Item
            name="passwordRepeat"
            label={t('auth.register.passwordRepeat')}
            dependencies={['password']}
            rules={[
              { required: true, message: t('validation.passwordRepeatRequired') },
              ({ getFieldValue }) => ({
                validator(_, value) {
                  if (!value || getFieldValue('password') === value) {
                    return Promise.resolve();
                  }
                  return Promise.reject(new Error(t('validation.passwordMismatch')));
                },
              }),
            ]}
          >
            <Input.Password autoComplete="new-password" />
          </Form.Item>
          <Button type="primary" htmlType="submit" block loading={loading}>
            {t('auth.register.submit')}
          </Button>
        </Form>
        <Typography.Paragraph style={{ marginTop: 16, marginBottom: 0 }}>
          {t('auth.register.haveAccount')} <Link to="/login">{t('auth.register.loginLink')}</Link>
        </Typography.Paragraph>
        <Typography.Paragraph className="muted" style={{ marginTop: 12 }}>
          {t('auth.register.hint')}
        </Typography.Paragraph>
      </Card>
    </div>
  );
}
