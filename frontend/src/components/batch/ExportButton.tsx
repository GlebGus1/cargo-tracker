import { useState } from 'react';
import { DownloadOutlined } from '@ant-design/icons';
import { App, Button } from 'antd';
import { downloadBatchExcel } from '../../api/batch.api';
import { errorMessage } from '../../api/client';

interface ExportButtonProps {
  batchId: number;
  size?: 'small' | 'middle' | 'large';
  type?: 'link' | 'text' | 'primary' | 'default';
  withText?: boolean;
}

/** Кнопка выгрузки партии в .xlsx: бэкенд отдаёт Blob, браузер скачивает файл. */
export function ExportButton({ batchId, size = 'small', type = 'link', withText = true }: ExportButtonProps) {
  const { message } = App.useApp();
  const [loading, setLoading] = useState(false);

  const onClick = async () => {
    setLoading(true);
    try {
      await downloadBatchExcel(batchId, `batch_${batchId}`);
      message.success('Файл .xlsx сформирован и скачан');
    } catch (error) {
      message.error(errorMessage(error, 'Не удалось выгрузить Excel'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <Button type={type} size={size} icon={<DownloadOutlined />} loading={loading} onClick={onClick}>
      {withText ? 'Excel' : null}
    </Button>
  );
}
