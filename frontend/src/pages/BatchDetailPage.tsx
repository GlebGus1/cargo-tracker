import { useCallback, useEffect, useMemo, useState } from 'react';
import { ArrowLeftOutlined, EditOutlined, ReloadOutlined } from '@ant-design/icons';
import { App, Alert, Button, Space, Tabs, Tag, Typography } from 'antd';
import { useTranslation } from 'react-i18next';
import { useNavigate, useParams } from 'react-router-dom';
import { batchApi } from '../api/batch.api';
import { errorMessage } from '../api/client';
import { boxApi } from '../api/box.api';
import { itemApi } from '../api/item.api';
import type { BatchItemResponse, BatchResponse, CargoBoxResponse } from '../api/types';
import { BatchFormModal } from '../components/batch/BatchFormModal';
import { ExportButton } from '../components/batch/ExportButton';
import { TrackingLinkButton, TrackingLinkText } from '../components/batch/TrackingLinkButton';
import { SummaryCards } from '../components/batch/SummaryCards';
import { BoxesTable } from '../components/boxes/BoxesTable';
import { ItemsTable } from '../components/items/ItemsTable';
import { READ_ONLY_STATUSES, STATUS_COLOR, statusLabelKey } from '../constants/batch';

export default function BatchDetailPage() {
  const { message } = App.useApp();
  const navigate = useNavigate();
  const { t } = useTranslation();
  const { batchId } = useParams<{ batchId: string }>();
  const id = Number(batchId);

  const [batch, setBatch] = useState<BatchResponse | null>(null);
  const [items, setItems] = useState<BatchItemResponse[]>([]);
  const [boxes, setBoxes] = useState<CargoBoxResponse[]>([]);
  const [loading, setLoading] = useState(false);
  const [editOpen, setEditOpen] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [loadedBatch, loadedItems, loadedBoxes] = await Promise.all([
        batchApi.get(id),
        itemApi.list(id),
        boxApi.list(id),
      ]);
      setBatch(loadedBatch);
      setItems(loadedItems);
      setBoxes(loadedBoxes);
    } catch (error) {
      message.error(errorMessage(error, t('batch.detail.loadedError')));
    } finally {
      setLoading(false);
    }
  }, [id, message, t]);

  useEffect(() => {
    if (Number.isFinite(id) && id > 0) {
      void load();
    }
  }, [id, load]);

  /**
   * Места по всем позициям: «принято / ожидается» для карточки сводки.
   *
   * Хук объявлен ДО ранних return ниже: количество вызовов хуков за рендер
   * должно всегда быть одинаковым, иначе React падает с ошибкой
   * «Rendered more hooks than during the previous render».
   * Массивы items/boxes всегда инициализированы ([]), поэтому пустая партия
   * даёт нули, а не обращение к null.
   */
  const packages = useMemo(
    () => ({
      received: (items ?? []).reduce((sum, item) => sum + (item.packagesReceived ?? 0), 0),
      expected: (items ?? []).reduce((sum, item) => sum + (item.packagesExpected ?? 0), 0),
    }),
    [items],
  );

  if (!Number.isFinite(id) || id <= 0) {
    return <Alert type="error" showIcon message={t('batch.detail.badId')} />;
  }

  if (!batch) {
    return (
      <Space direction="vertical" size="middle" style={{ width: '100%' }}>
        <Button icon={<ArrowLeftOutlined />} onClick={() => navigate('/')}>
          {t('common.back')}
        </Button>
        <Alert
          type="info"
          showIcon
          message={t('batch.detail.loadingTitle')}
          description={t('batch.detail.loadingText')}
        />
      </Space>
    );
  }

  // Ниже только вычисления и JSX — никаких хуков после ранних выходов.
  const readOnly = READ_ONLY_STATUSES.includes(batch.status);

  return (
    <Space direction="vertical" size="large" style={{ width: '100%' }}>
      <Space align="center" style={{ width: '100%', justifyContent: 'space-between' }} wrap>
        <Space align="center" wrap>
          <Button icon={<ArrowLeftOutlined />} onClick={() => navigate('/')}>
            {t('common.back')}
          </Button>
          <Typography.Title level={3} className="page-title" style={{ margin: 0 }}>
            {batch.name}
          </Typography.Title>
          <Tag color={STATUS_COLOR[batch.status]}>{t(statusLabelKey(batch.status))}</Tag>
          {batch.clientCode ? <Tag color="blue">{t('batch.detail.clientCode', { code: batch.clientCode })}</Tag> : null}
        </Space>
        <Space wrap>
          <TrackingLinkButton token={batch.publicTrackingToken} />
          <Button icon={<ReloadOutlined />} onClick={() => void load()} loading={loading}>
            {t('common.recalculate')}
          </Button>
          <Button
            icon={<EditOutlined />}
            onClick={() => setEditOpen(true)}
            disabled={readOnly}
          >
            {t('batch.detail.settings')}
          </Button>
          <ExportButton batchId={batch.id} type="primary" />
        </Space>
      </Space>

      {readOnly ? (
        <Alert
          type="warning"
          showIcon
          message={t('batch.detail.readOnlyTitle')}
          description={t('batch.detail.readOnlyText')}
        />
      ) : null}

      <SummaryCards batch={batch} packages={packages} />

      {batch.publicTrackingToken ? (
        <Space direction="vertical" size={2} style={{ width: '100%' }}>
          <span className="muted">{t('batch.detail.trackLinkHint')}</span>
          <TrackingLinkText token={batch.publicTrackingToken} />
        </Space>
      ) : null}

      <Tabs
        defaultActiveKey="items"
        items={[
          {
            key: 'items',
            label: t('batch.detail.tabItems', { total: items.length }),
            children: (
              <ItemsTable
                batch={batch}
                items={items}
                boxes={boxes}
                loading={loading}
                readOnly={readOnly}
                onChanged={() => void load()}
              />
            ),
          },
          {
            key: 'boxes',
            label: t('batch.detail.tabBoxes', { total: boxes.length }),
            children: (
              <BoxesTable
                batch={batch}
                boxes={boxes}
                loading={loading}
                readOnly={readOnly}
                onChanged={() => void load()}
              />
            ),
          },
        ]}
      />

      <BatchFormModal
        open={editOpen}
        batch={batch}
        onClose={() => setEditOpen(false)}
        onSaved={() => void load()}
      />
    </Space>
  );
}
