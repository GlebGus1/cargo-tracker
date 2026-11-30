import { useState } from 'react';
import { DownloadOutlined } from '@ant-design/icons';
import { App, Button } from 'antd';
import { useTranslation } from 'react-i18next';
import { downloadBatchExcel } from '../../api/batch.api';
import { errorMessage } from '../../api/client';

interface ExportButtonProps {
  batchId: number;
  size?: 'small' | 'middle' | 'large';
  type?: 'link' | 'text' | 'primary' | 'default';
  withText?: boolean;
}

/**
 * Кнопка выгрузки партии в .xlsx.
 * Язык интерфейса уходит на бэкенд параметром `?lang=` — подписи колонок
 * в файле получаются на том же языке, что и экран.
 */
export function ExportButton({ batchId, size = 'small', type = 'link', withText = true }: ExportButtonProps) {
  const { message } = App.useApp();
  const { t, i18n } = useTranslation();
  const [loading, setLoading] = useState(false);

  const onClick = async () => {
    setLoading(true);
    const lang = i18n.language;
    try {
      await downloadBatchExcel(batchId, t('export.defaultFileName', { id: batchId }), lang);
      message.success(t('export.success', { lang }));
    } catch (error) {
      message.error(errorMessage(error, t('export.error')));
    } finally {
      setLoading(false);
    }
  };

  return (
    <Button type={type} size={size} icon={<DownloadOutlined />} loading={loading} onClick={onClick}>
      {withText ? t('export.button') : null}
    </Button>
  );
}
