import { useCallback, useEffect, useState } from 'react';
import { ArrowLeftOutlined, EditOutlined, ReloadOutlined } from '@ant-design/icons';
import { App, Alert, Button, Space, Tabs, Tag, Typography } from 'antd';
import { useNavigate, useParams } from 'react-router-dom';
import { batchApi } from '../api/batch.api';
import { errorMessage } from '../api/client';
import { boxApi } from '../api/box.api';
import { itemApi } from '../api/item.api';
import type { BatchItemResponse, BatchResponse, CargoBoxResponse } from '../api/types';
import { BatchFormModal } from '../components/batch/BatchFormModal';
import { ExportButton } from '../components/batch/ExportButton';
import { SummaryCards } from '../components/batch/SummaryCards';
import { BoxesTable } from '../components/boxes/BoxesTable';
import { ItemsTable } from '../components/items/ItemsTable';
import { READ_ONLY_STATUSES, STATUS_COLOR, STATUS_LABEL } from '../constants/batch';

export default function BatchDetailPage() {
  const { message } = App.useApp();
  const navigate = useNavigate();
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
      message.error(errorMessage(error, 'Не удалось загрузить партию'));
    } finally {
      setLoading(false);
    }
  }, [id, message]);

  useEffect(() => {
    if (Number.isFinite(id) && id > 0) {
      void load();
    }
  }, [id, load]);

  if (!Number.isFinite(id) || id <= 0) {
    return <Alert type="error" showIcon message="Некорректный идентификатор партии" />;
  }

  if (!batch) {
    return (
      <Space direction="vertical" size="middle" style={{ width: '100%' }}>
        <Button icon={<ArrowLeftOutlined />} onClick={() => navigate('/')}>
          К списку партий
        </Button>
        <Alert
          type="info"
          showIcon
          message="Загружаем партию..."
          description="Если сообщения об ошибках нет, партия могла быть удалена."
        />
      </Space>
    );
  }

  const readOnly = READ_ONLY_STATUSES.includes(batch.status);

  return (
    <Space direction="vertical" size="large" style={{ width: '100%' }}>
      <Space align="center" style={{ width: '100%', justifyContent: 'space-between' }} wrap>
        <Space align="center" wrap>
          <Button icon={<ArrowLeftOutlined />} onClick={() => navigate('/')}>
            назад
          </Button>
          <Typography.Title level={3} className="page-title" style={{ margin: 0 }}>
            {batch.name}
          </Typography.Title>
          <Tag color={STATUS_COLOR[batch.status]}>{STATUS_LABEL[batch.status]}</Tag>
        </Space>
        <Space wrap>
          <Button icon={<ReloadOutlined />} onClick={() => void load()} loading={loading}>
            Пересчитать
          </Button>
          <Button
            icon={<EditOutlined />}
            onClick={() => setEditOpen(true)}
            disabled={readOnly}
          >
            Настройки партии
          </Button>
          <ExportButton batchId={batch.id} type="primary" />
        </Space>
      </Space>

      {readOnly ? (
        <Alert
          type="warning"
          showIcon
          message="Партия закрыта: изменения заблокированы"
          description="Себестоимость зафиксирована. Чтобы править, смените статус на «Черновик» или «В пути»."
        />
      ) : null}

      <SummaryCards batch={batch} />

      <Tabs
        defaultActiveKey="items"
        items={[
          {
            key: 'items',
            label: `Товары (${items.length})`,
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
            label: `Коробки карго (${boxes.length})`,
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
