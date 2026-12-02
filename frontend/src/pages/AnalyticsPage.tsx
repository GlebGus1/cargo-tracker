import { useCallback, useEffect, useState } from 'react';
import { ReloadOutlined } from '@ant-design/icons';
import { Alert, App, Button, Card, Col, Row, Space, Statistic, Tag, Typography } from 'antd';
import { useTranslation } from 'react-i18next';
import { analyticsApi } from '../api/analytics.api';
import { errorMessage } from '../api/client';
import type { AnalyticsSummary, BatchStatus } from '../api/types';
import { STATUS_COLOR, STATUS_VALUES, statusLabelKey } from '../constants/batch';
import { amountValue } from '../utils/format';

/**
 * Экран аналитики: итоги по всем партиям текущего пользователя.
 *
 * Все числа считаются на бэкенде (SQL-агрегации в репозиториях + AnalyticsService),
 * здесь только выводим. Важный нюанс: если партии ведутся в разных местных
 * валютах, суммы нельзя складывать — бэкенд присылает список `currencies`,
 * и мы показываем предупреждение.
 */
export default function AnalyticsPage() {
  const { message } = App.useApp();
  const { t } = useTranslation();
  const [data, setData] = useState<AnalyticsSummary | null>(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setData(await analyticsApi.summary());
    } catch (error) {
      message.error(errorMessage(error, t('analytics.loadedError')));
    } finally {
      setLoading(false);
    }
  }, [message, t]);

  useEffect(() => {
    void load();
  }, [load]);

  const currency = data && data.currencies.length === 1 ? data.currencies[0] : '';
  const kg = t('units.kg');
  const m3 = t('units.m3');

  return (
    <Space direction="vertical" size="large" style={{ width: '100%' }}>
      <Space align="center" style={{ width: '100%', justifyContent: 'space-between' }} wrap>
        <div>
          <Typography.Title level={3} className="page-title" style={{ margin: 0 }}>
            {t('analytics.title')}
          </Typography.Title>
          <span className="muted">{t('analytics.subtitle')}</span>
        </div>
        <Button icon={<ReloadOutlined />} onClick={() => void load()} loading={loading}>
          {t('common.refresh')}
        </Button>
      </Space>

      {data && data.currencies.length > 1 ? (
        <Alert
          type="warning"
          showIcon
          message={t('analytics.currencyWarning', { currencies: data.currencies.join(', ') })}
        />
      ) : null}

      <Row gutter={[16, 16]}>
        <Col xs={24} md={12} xl={6}>
          <Card size="small" title={t('analytics.overviewCard')} loading={loading}>
            <Space direction="vertical" size={4}>
              <Statistic title={t('analytics.batches')} value={data?.batchesCount ?? 0} />
              <Statistic title={t('analytics.items')} value={data?.itemsCount ?? 0} />
              <Statistic title={t('analytics.boxes')} value={data?.boxesCount ?? 0} />
              <span className="muted nowrap">
                {t('analytics.packagesReceived')}: {amountValue(data?.packagesReceived ?? 0, 0)} /{' '}
                {t('analytics.packagesExpected')}: {amountValue(data?.packagesExpected ?? 0, 0)}
              </span>
            </Space>
          </Card>
        </Col>

        <Col xs={24} md={12} xl={6}>
          <Card size="small" title={t('analytics.costsCard')} loading={loading}>
            <Space direction="vertical" size={4}>
              <Statistic
                title={t('analytics.totalCost')}
                value={data?.totalCost ?? 0}
                precision={2}
                suffix={currency}
                valueStyle={{ color: '#1677ff', fontWeight: 700 }}
              />
              <Statistic title={t('analytics.goods')} value={data?.goodsCost ?? 0} precision={2} suffix={currency} />
              <Statistic
                title={t('analytics.chinaShipping')}
                value={data?.chinaShippingCost ?? 0}
                precision={2}
                suffix={currency}
              />
              <Statistic
                title={t('analytics.commission')}
                value={data?.buyerCommissionCost ?? 0}
                precision={2}
                suffix={currency}
              />
              <Statistic title={t('analytics.cargo')} value={data?.cargoCost ?? 0} precision={2} suffix={currency} />
            </Space>
          </Card>
        </Col>

        <Col xs={24} md={12} xl={6}>
          <Card size="small" title={t('analytics.paymentsCard')} loading={loading}>
            <Space direction="vertical" size={4}>
              <Statistic
                title={t('analytics.prepayment')}
                value={data?.prepayment ?? 0}
                precision={2}
                suffix={currency}
              />
              <Statistic
                title={t('analytics.balanceDue')}
                value={data?.balanceDue ?? 0}
                precision={2}
                suffix={currency}
                valueStyle={{ color: '#cf1322', fontWeight: 700 }}
              />
              <Statistic title={t('analytics.overpaid')} value={data?.overpaid ?? 0} precision={2} suffix={currency} />
              <Statistic title={t('analytics.cargoUsd')} value={data?.cargoCostUsd ?? 0} precision={2} suffix="USD" />
            </Space>
          </Card>
        </Col>

        <Col xs={24} md={12} xl={6}>
          <Card size="small" title={t('analytics.weightsCard')} loading={loading}>
            <Space direction="vertical" size={4}>
              <Statistic
                title={t('analytics.netWeight')}
                value={data?.netWeightKg ?? 0}
                precision={3}
                suffix={kg}
              />
              <Statistic
                title={t('analytics.grossWeight')}
                value={data?.grossWeightKg ?? 0}
                precision={3}
                suffix={kg}
              />
              <Statistic
                title={t('analytics.netVolume')}
                value={data?.netVolumeCbm ?? 0}
                precision={4}
                suffix={m3}
              />
              <Statistic
                title={t('analytics.boxVolume')}
                value={data?.boxVolumeCbm ?? 0}
                precision={4}
                suffix={m3}
              />
            </Space>
          </Card>
        </Col>
      </Row>

      <Row gutter={[16, 16]}>
        <Col xs={24} md={12}>
          <Card size="small" title={t('analytics.statusesCard')} loading={loading}>
            <Space direction="vertical" size={6}>
              {STATUS_VALUES.map((status) => (
                <StatusLine key={status} status={status} count={data?.batchesByStatus?.[status] ?? 0} total={data?.batchesCount ?? 0} />
              ))}
            </Space>
          </Card>
        </Col>

        <Col xs={24} md={12}>
          <Card size="small" title={t('analytics.ratesCard')} loading={loading}>
            <Space direction="vertical" size={4}>
              <Statistic
                title={t('analytics.rateCargoPerKgUsd')}
                value={data?.averageTariffPerKgUsd ?? 0}
                precision={3}
                suffix="USD"
              />
              <Statistic
                title={t('analytics.rateCargoPerKgLocal')}
                value={data?.averageCargoCostPerKgLocal ?? 0}
                precision={3}
                suffix={currency}
              />
              <Statistic
                title={t('analytics.rateCargoPerCbmLocal')}
                value={data?.averageCargoCostPerCbmLocal ?? 0}
                precision={3}
                suffix={currency}
              />
              <Statistic
                title={t('analytics.rateTotalPerKgLocal')}
                value={data?.averageTotalCostPerKgLocal ?? 0}
                precision={3}
                suffix={currency}
              />
              <span className="muted">{t('analytics.rateHint')}</span>
            </Space>
          </Card>
        </Col>
      </Row>
    </Space>
  );
}

/** Одна строка распределения партий по статусам: тег + количество и доля. */
function StatusLine({ status, count, total }: { status: BatchStatus; count: number; total: number }) {
  const { t } = useTranslation();
  const share = total > 0 ? Math.round((count / total) * 100) : 0;

  return (
    <Space align="center" wrap>
      <Tag color={STATUS_COLOR[status]}>{t(statusLabelKey(status))}</Tag>
      <span className="nowrap">{amountValue(count, 0)}</span>
      <span className="muted nowrap">{share} %</span>
    </Space>
  );
}
