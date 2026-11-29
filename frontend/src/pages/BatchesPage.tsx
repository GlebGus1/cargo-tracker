import { useCallback, useEffect, useMemo, useState } from 'react';
import { DeleteOutlined, EditOutlined, PlusOutlined, ReloadOutlined } from '@ant-design/icons';
import {
  App,
  Button,
  Card,
  Col,
  Popconfirm,
  Row,
  Space,
  Statistic,
  Table,
  Tag,
  Tooltip,
  Typography,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { Link, useNavigate } from 'react-router-dom';
import { batchApi } from '../api/batch.api';
import { errorMessage } from '../api/client';
import type { BatchResponse, BatchStatus } from '../api/types';
import { BatchFormModal } from '../components/batch/BatchFormModal';
import { ExportButton } from '../components/batch/ExportButton';
import { READ_ONLY_STATUSES, STATUS_COLOR, STATUS_LABEL } from '../constants/batch';
import { dateTime, moneyValue, percentValue, rateValue, weightValue } from '../utils/format';

export default function BatchesPage() {
  const { message } = App.useApp();
  const navigate = useNavigate();
  const [batches, setBatches] = useState<BatchResponse[]>([]);
  const [loading, setLoading] = useState(false);
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<BatchResponse | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setBatches(await batchApi.list());
    } catch (error) {
      message.error(errorMessage(error, 'Не удалось загрузить партии'));
    } finally {
      setLoading(false);
    }
  }, [message]);

  useEffect(() => {
    void load();
  }, [load]);

  const totals = useMemo(
    () => ({
      cost: batches.reduce((sum, b) => sum + b.summary.totalCost, 0),
      cargo: batches.reduce((sum, b) => sum + b.summary.cargoCost, 0),
      netWeight: batches.reduce((sum, b) => sum + b.summary.netWeightKg, 0),
      items: batches.reduce((sum, b) => sum + b.summary.itemsCount, 0),
    }),
    [batches],
  );

  const onRemove = async (batchId: number) => {
    try {
      await batchApi.remove(batchId);
      message.success('Партия удалена');
      void load();
    } catch (error) {
      message.error(errorMessage(error, 'Не удалось удалить партию'));
    }
  };

  const columns: ColumnsType<BatchResponse> = [
    {
      title: 'Партия',
      dataIndex: 'name',
      render: (name: string, row) => (
        <Space direction="vertical" size={0}>
          <Link to={`/batches/${row.id}`} style={{ fontWeight: 600 }}>
            {name}
          </Link>
          <span className="muted">
            создана {dateTime(row.createdAt)}
            {row.comment ? ` · ${row.comment}` : ''}
          </span>
        </Space>
      ),
    },
    {
      title: 'Статус',
      dataIndex: 'status',
      width: 140,
      render: (status: BatchStatus) => <Tag color={STATUS_COLOR[status]}>{STATUS_LABEL[status]}</Tag>,
    },
    {
      title: 'Курсы',
      dataIndex: 'rateCnyToLocal',
      width: 170,
      render: (_, row) => (
        <Space direction="vertical" size={0}>
          <span className="nowrap">CNY {rateValue(row.rateCnyToLocal)}</span>
          <span className="nowrap muted">USD {rateValue(row.rateUsdToLocal)}</span>
        </Space>
      ),
    },
    {
      title: 'Комиссия',
      dataIndex: 'commissionPercent',
      width: 110,
      render: (value: number) => percentValue(value),
    },
    {
      title: 'Тов / Кор',
      width: 110,
      render: (_, row) => `${row.itemsCount} / ${row.boxesCount}`,
    },
    {
      title: 'Вес (нетто / брутто)',
      width: 170,
      render: (_, row) => (
        <span className="nowrap">
          {weightValue(row.summary.netWeightKg)} / {weightValue(row.summary.grossWeightKg)}
        </span>
      ),
    },
    {
      title: 'Карго',
      width: 140,
      render: (_, row) => (
        <Tooltip title={`Товар ${moneyValue(row.summary.goodsCost)} + КНР ${moneyValue(row.summary.chinaShippingCost)} + комиссия ${moneyValue(row.summary.buyerCommissionCost)}`}>
          <span className="nowrap">{moneyValue(row.summary.cargoCost, row.localCurrency)}</span>
        </Tooltip>
      ),
    },
    {
      title: 'Себестоимость',
      width: 160,
      render: (_, row) => (
        <span className="total-cell nowrap">{moneyValue(row.summary.totalCost, row.localCurrency)}</span>
      ),
    },
    {
      title: 'Действия',
      width: 220,
      render: (_, row) => {
        const readOnly = READ_ONLY_STATUSES.includes(row.status);
        return (
          <Space>
            <Button size="small" onClick={() => navigate(`/batches/${row.id}`)}>
              Открыть
            </Button>
            <Button
              size="small"
              icon={<EditOutlined />}
              disabled={readOnly}
              onClick={() => {
                setEditing(row);
                setModalOpen(true);
              }}
            />
            <ExportButton batchId={row.id} />
            <Popconfirm
              title="Удалить партию вместе с товарами и коробками?"
              okText="Удалить"
              cancelText="Отмена"
              onConfirm={() => void onRemove(row.id)}
            >
              <Button size="small" danger icon={<DeleteOutlined />} disabled={readOnly} />
            </Popconfirm>
          </Space>
        );
      },
    },
  ];

  return (
    <Space direction="vertical" size="large" style={{ width: '100%' }}>
      <Row justify="space-between" align="middle">
        <Col>
          <Typography.Title level={3} className="page-title">
            Партии закупок
          </Typography.Title>
          <span className="muted">1688 / Taobao → карго → расчёт себестоимости единицы товара</span>
        </Col>
        <Col>
          <Space>
            <Button icon={<ReloadOutlined />} onClick={() => void load()} loading={loading}>
              Обновить
            </Button>
            <Button
              type="primary"
              icon={<PlusOutlined />}
              onClick={() => {
                setEditing(null);
                setModalOpen(true);
              }}
            >
              Новая партия
            </Button>
          </Space>
        </Col>
      </Row>

      <Row gutter={16}>
        <Col xs={12} md={6}>
          <Card size="small">
            <Statistic title="Партий в работе" value={batches.length} />
          </Card>
        </Col>
        <Col xs={12} md={6}>
          <Card size="small">
            <Statistic title="Товарных позиций" value={totals.items} />
          </Card>
        </Col>
        <Col xs={12} md={6}>
          <Card size="small">
            <Statistic title="Карго (все партии)" value={totals.cargo} precision={2} suffix="мест." />
          </Card>
        </Col>
        <Col xs={12} md={6}>
          <Card size="small">
            <Statistic title="Себестоимость (все партии)" value={totals.cost} precision={2} suffix="мест." />
          </Card>
        </Col>
      </Row>

      <Card>
        <Table<BatchResponse>
          rowKey="id"
          columns={columns}
          dataSource={batches}
          loading={loading}
          scroll={{ x: 1250 }}
          pagination={{ pageSize: 10, showSizeChanger: false }}
          locale={{ emptyText: 'Партий пока нет — создайте первую и заполните курсы валют' }}
        />
      </Card>

      <BatchFormModal
        open={modalOpen}
        batch={editing}
        onClose={() => setModalOpen(false)}
        onSaved={() => void load()}
      />
    </Space>
  );
}
