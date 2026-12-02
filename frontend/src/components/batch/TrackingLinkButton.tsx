import { LinkOutlined } from '@ant-design/icons';
import { App, Button, Tooltip, Typography } from 'antd';
import { useTranslation } from 'react-i18next';
import { publicTrackingUrl } from '../../api/tracking.api';

interface TrackingLinkButtonProps {
  /** Токен публичной ссылки; бэкенд даёт его для всех партий (старым — при открытии). */
  token?: string | null;
}

/**
 * Кнопка копирования публичной ссылки трекинга для клиента.
 *
 * Ссылка собирается из токена партии: `/track/{token}`. Страница открыта без
 * авторизации и без закупочных цен/курсов, поэтому её можно слать клиенту.
 */
export function TrackingLinkButton({ token }: TrackingLinkButtonProps) {
  const { message } = App.useApp();
  const { t } = useTranslation();

  const copy = async () => {
    if (!token) {
      message.warning(t('batch.detail.linkUnavailable'));
      return;
    }
    const url = publicTrackingUrl(token);
    try {
      await navigator.clipboard.writeText(url);
      message.success(t('batch.detail.linkCopied'));
    } catch {
      message.error(t('batch.detail.linkCopyFailed'));
    }
  };

  return (
    <Tooltip title={token ? t('batch.detail.trackLinkHint') : t('batch.detail.linkUnavailable')}>
      <Button
        icon={<LinkOutlined />}
        onClick={() => void copy()}
        disabled={!token}
      >
        {t('batch.detail.copyLink')}
      </Button>
    </Tooltip>
  );
}

/** Короткая текстовая подсказка со ссылкой (удобно вставить в мессенджер вручную). */
export function TrackingLinkText({ token }: TrackingLinkButtonProps) {
  if (!token) {
    return null;
  }
  return (
    <Typography.Text copyable={{ text: publicTrackingUrl(token) }} className="muted">
      {publicTrackingUrl(token)}
    </Typography.Text>
  );
}
