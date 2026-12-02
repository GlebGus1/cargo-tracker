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
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router-dom';
import { batchApi } from '../api/batch.api';
import { errorMessage } from '../api/client';
import type { BatchResponse, BatchStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { BatchFormModal } from '../components/batch/BatchFormModal';
import { ExportButton } from '../components/batch/ExportButton';
import { usePlanGate } from '../components/plan/PlanGateProvider';
import { usePlanInfo } from '../components/plan/usePlanInfo';
import { READ_ONLY_STATUSES, STATUS_COLOR, statusLabelKey } from '../constants/batch';
import { dateTime, moneyValue, percentValue, rateValue, volumeValue, weightValue } from '../utils/format';

export default function BatchesPage() {
  const { message } = App.useApp();
  const navigate = useNavigate();
  const { t } = useTranslation();
  const { user } = useAuth();
  const { openProModal } = usePlanGate();
  const freePlan = Boolean(user && user.role !== 'ADMIN' && !user.proActive);
  const { info } = usePlanInfo(freePlan);
  const [batches, setBatches] = useState<BatchResponse[]>([]);
  const [loading, setLoading] = useState(false);
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<BatchResponse | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setBatches(await batchApi.list());
    } catch (error) {
      message.error(errorMessage(error, t('batches.messages.loadedError')));
    } finally {
      setLoading(false);
    }
  }, [message, t]);

  useEffect(() => {
    // load меняется и при смене языка (сообщения об ошибках берутся из словаря),
    // поэтому список просто перечитывается после переключения языка.
    void load();
  }, [load]);

  const totals = useMemo(
    () => ({
      cost: batches.reduce((sum, b) => sum + b.summary.totalCost, 0),
      cargo: batches.reduce((sum, b) => sum + b.summary.cargoCost, 0),
      items: batches.reduce((sum, b) => sum + b.summary.itemsCount, 0),
      volume: batches.reduce((sum, b) => sum + (b.summary.boxVolumeCbm ?? 0), 0),
    }),
    [batches],
  );

  /**
   * Валюта локальных сумм в сводке. Партии одного аккаунта ведут в одной местной
   * валюте, поэтому берём валюту первой партии; «мест.» подписью быть не могло —
   * это деньги, а не количество мест.
   */
  const localCurrency = batches[0]?.localCurrency ?? '';

  const onRemove = async (batchId: number) => {
    try {
      await batchApi.remove(batchId);
      message.success(t('batches.messages.deleted'));
      void load();
    } catch (error) {
      message.error(errorMessage(error, t('batches.messages.deleteError')));
    }
  };

  const columns: ColumnsType<BatchResponse> = [
    {
      title: t('batches.columns.name'),
      dataIndex: 'name',
      render: (name: string, row) => (
        <Space direction="vertical" size={0}>
          <Link to={`/batches/${row.id}`} style={{ fontWeight: 600 }}>
            {name}
          </Link>
          <span className="muted">
            {t('batches.created', { date: dateTime(row.createdAt) })}
            {row.comment ? ` · ${row.comment}` : ''}
          </span>
        </Space>
      ),
    },
    {
      title: t('batches.columns.status'),
      dataIndex: 'status',
      width: 110,
      render: (status: BatchStatus) => <Tag color={STATUS_COLOR[status]}>{t(statusLabelKey(status))}</Tag>,
    },
    {
      title: t('batches.columns.client'),
      dataIndex: 'clientCode',
      width: 110,
      render: (_: unknown, row: BatchResponse) => (
        <Space direction="vertical" size={0}>
          <span className="nowrap">{row.clientCode || t('common.dash')}</span>
          {row.balanceDue > 0 ? (
            <span className="nowrap total-cell" style={{ color: '#cf1322' }}>
              {moneyValue(row.balanceDue, row.localCurrency)}
            </span>
          ) : (
            <span className="muted nowrap">{t('batch.summary.fullyPaid')}</span>
          )}
        </Space>
      ),
    },
    {
      title: t('batches.columns.rates'),
      dataIndex: 'rateCnyToLocal',
      width: 120,
      render: (_, row) => (
        <Space direction="vertical" size={0}>
          <span className="nowrap">CNY {rateValue(row.rateCnyToLocal)}</span>
          <span className="nowrap muted">USD {rateValue(row.rateUsdToLocal)}</span>
        </Space>
      ),
    },
    {
      title: t('batches.columns.commission'),
      dataIndex: 'commissionPercent',
      width: 70,
      render: (value: number) => percentValue(value),
    },
    {
      title: t('batches.columns.counts'),
      width: 70,
      render: (_, row) => `${row.itemsCount} / ${row.boxesCount}`,
    },
    {
      title: t('batches.columns.weight'),
      width: 120,
      render: (_, row) => (
        <span className="nowrap">
          {weightValue(row.summary.netWeightKg, t('units.kg'))} / {weightValue(row.summary.grossWeightKg, t('units.kg'))}
        </span>
      ),
    },
    {
      title: t('batches.columns.volume', { unit: t('units.m3') }),
      width: 130,
      render: (_, row) => (
        <Space direction="vertical" size={0}>
          <span className="volume-cell nowrap">{volumeValue(row.summary.netVolumeCbm, t('units.m3'))}</span>
          <span className="volume-cell nowrap muted">
            {t('boxes.tagBillingVolume')}: {volumeValue(row.summary.boxVolumeCbm, t('units.m3'))}
          </span>
        </Space>
      ),
    },
    {
      title: t('batches.columns.cargo'),
      width: 110,
      render: (_, row) => (
        <Tooltip
          title={t('batches.tooltip.cargoBreakdown', {
            goods: moneyValue(row.summary.goodsCost),
            shipping: moneyValue(row.summary.chinaShippingCost),
            commission: moneyValue(row.summary.buyerCommissionCost),
          })}
        >
          <span className="nowrap">{moneyValue(row.summary.cargoCost, row.localCurrency)}</span>
        </Tooltip>
      ),
    },
    {
      title: t('batches.columns.cost'),
      width: 110,
      render: (_, row) => (
        <span className="total-cell nowrap">{moneyValue(row.summary.totalCost, row.localCurrency)}</span>
      ),
    },
    {
      title: t('batches.columns.actions'),
      width: 170,
      render: (_, row) => {
        const readOnly = READ_ONLY_STATUSES.includes(row.status);
        return (
          <Space size={4}>
            <Button size="small" type="link" onClick={() => navigate(`/batches/${row.id}`)}>
              {t('common.open')}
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
            {/* Кнопка без подписи: колонка действий и так узкая, а подпись даёт tooltip. */}
            <Tooltip title={t('export.button')}>
              <ExportButton batchId={row.id} withText={false} />
            </Tooltip>
            <Popconfirm
              title={t('batches.confirmDelete')}
              okText={t('common.delete')}
              cancelText={t('common.cancel')}
              okButtonProps={{ danger: true }}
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
            {t('batches.title')}
          </Typography.Title>
          <span className="muted">{t('batches.subtitle')}</span>
          {/* Подсказка про лимит FREE: пользователь узнаёт о границе до ошибки 403. */}
          {freePlan && info ? (
            <div className="hint-block">
              <span>
                {t('batches.freeHint', { used: batches.length, limit: info.freeBatchLimit })}
              </span>
              <Button type="link" size="small" style={{ paddingInline: 0 }} onClick={openProModal}>
                {t('batches.freeHintAction')}
              </Button>
            </div>
          ) : null}
        </Col>
        <Col>
          <Space>
            <Button icon={<ReloadOutlined />} onClick={() => void load()} loading={loading}>
              {t('common.refresh')}
            </Button>
            <Button
              type="primary"
              icon={<PlusOutlined />}
              onClick={() => {
                setEditing(null);
                setModalOpen(true);
              }}
            >
              {t('batches.new')}
            </Button>
          </Space>
        </Col>
      </Row>

      <Row gutter={16}>
        <Col xs={12} md={6}>
          <Card size="small">
            <Statistic title={t('batches.stats.inWork')} value={batches.length} />
          </Card>
        </Col>
        <Col xs={12} md={6}>
          <Card size="small">
            <Statistic title={t('batches.stats.items')} value={totals.items} />
          </Card>
        </Col>
        <Col xs={12} md={6}>
          <Card size="small">
            <Statistic
              title={t('batches.stats.cargo')}
              value={moneyValue(totals.cargo, localCurrency)}
            />
          </Card>
        </Col>
        <Col xs={12} md={6}>
          <Card size="small">
            <Statistic
              title={t('batches.stats.cost')}
              value={moneyValue(totals.cost, localCurrency)}
            />
          </Card>
        </Col>
      </Row>

      <Card>
        <Table<BatchResponse>
          rowKey="id"
          columns={columns}
          dataSource={batches}
          loading={loading}
          size="small"
          /* Ширина подобрана под реальное содержимое: на типовом экране 1440px
             таблица умещается целиком, горизонтальная прокрутка не нужна. */
          scroll={{ x: 1240 }}
          pagination={{ pageSize: 10, showSizeChanger: false }}
          locale={{ emptyText: t('batches.empty') }}
        />
      </Card>

      <BatchFormModal
        open={modalOpen}
        batch={editing}
        onClose={() => setModalOpen(false)}
        onSaved={() => void load()}
        onPlanRequired={openProModal}
      />
    </Space>
  );
}
