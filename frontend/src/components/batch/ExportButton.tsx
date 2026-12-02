import { useState } from 'react';
import { DownloadOutlined } from '@ant-design/icons';
import { App, Button } from 'antd';
import { useTranslation } from 'react-i18next';
import { downloadBatchExcel } from '../../api/batch.api';
import { errorMessage, isProRequiredError } from '../../api/client';
import { usePlanGate } from '../plan/PlanGateProvider';

interface ExportButtonProps {
  batchId: number;
  size?: 'small' | 'middle' | 'large';
  type?: 'link' | 'text' | 'primary' | 'default';
  withText?: boolean;
  disabled?: boolean;
}

/**
 * Кнопка выгрузки партии в .xlsx.
 * Язык интерфейса уходит на бэкенд параметром `?lang=` — подписи колонок
 * в файле получаются на том же языке, что и экран.
 *
 * На тарифе FREE бэкенд отвечает 403 с кодом PRO_REQUIRED: такого пользователя
 * не «лупим» сообщением об ошибке, а открываем модалку с условиями PRO.
 */
export function ExportButton({
  batchId,
  size = 'small',
  type = 'link',
  withText = true,
  disabled = false,
}: ExportButtonProps) {
  const { message } = App.useApp();
  const { t, i18n } = useTranslation();
  const { openProModal } = usePlanGate();
  const [loading, setLoading] = useState(false);

  const onClick = async () => {
    setLoading(true);
    const lang = i18n.language;
    try {
      await downloadBatchExcel(batchId, t('export.defaultFileName', { id: batchId }), lang);
      message.success(t('export.success', { lang }));
    } catch (error) {
      message.error(errorMessage(error, t('export.error')));
      if (isProRequiredError(error)) {
        openProModal();
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <Button type={type} size={size} icon={<DownloadOutlined />} loading={loading} disabled={disabled} onClick={onClick}>
      {withText ? t('export.button') : null}
    </Button>
  );
}
