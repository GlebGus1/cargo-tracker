import { useEffect, useState } from 'react';
import { AxiosError } from 'axios';
import { Alert, Card, Col, Row, Space, Spin, Statistic, Steps, Tag, Typography } from 'antd';
import { useTranslation } from 'react-i18next';
import { useParams } from 'react-router-dom';
import { errorMessage } from '../api/client';
import { trackingApi } from '../api/tracking.api';
import type { BatchStatus, PublicTracking } from '../api/types';
import { LanguageSwitcher } from '../components/LanguageSwitcher';
import { TrackBoxesTable } from '../components/tracking/TrackBoxesTable';
import { TrackItemsTable } from '../components/tracking/TrackItemsTable';
import { STATUS_COLOR, statusLabelKey } from '../constants/batch';
import { dateTime, moneyValue, volumeValue, weightValue } from '../utils/format';

/** Порядок «жизни» партии для полоски статуса (отменённую показываем отдельно). */
const TRACK_STEPS: BatchStatus[] = ['DRAFT', 'PURCHASING', 'IN_TRANSIT', 'RECEIVED', 'CLOSED'];

/**
 * Публичная страница отслеживания заказа: `/track/{token}`.
 *
 * Авторизации нет — вместо неё случайный токен партии. Данные берём из
 * `GET /api/public/track/{token}`: бэкенд отдаёт только состав заказа, места,
 * вес/объём, фотофиксацию и взаиморасчёты (без закупочных цен и курсов).
 */
export default function TrackPage() {
  const { t } = useTranslation();
  const { token } = useParams<{ token: string }>();
  const [data, setData] = useState<PublicTracking | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!token) {
      setError(t('track.notFound'));
      setLoading(false);
      return;
    }
    setLoading(true);
    trackingApi
      .track(token)
      .then((result) => {
        setData(result);
        setError(null);
      })
      .catch((err: unknown) => {
        setData(null);
        setError(
          err instanceof AxiosError && err.response?.status === 404
            ? t('track.notFound')
            : errorMessage(err, t('track.loadedError')),
        );
      })
      .finally(() => setLoading(false));
  }, [token, t]);

  const kg = t('units.kg');
  const m3 = t('units.m3');

  return (
    <div className="track-page">
      <Space align="center" style={{ width: '100%', justifyContent: 'flex-end' }}>
        <LanguageSwitcher onDark={false} />
      </Space>

      {loading ? (
        <div style={{ padding: 64, textAlign: 'center' }}>
          <Spin size="large" />
        </div>
      ) : null}

      {!loading && error ? (
        <Alert
          type="warning"
          showIcon
          message={t('track.title')}
          description={
            <>
              <div style={{ fontWeight: 600 }}>{error}</div>
              <div className="muted">{t('track.notFoundText')}</div>
            </>
          }
        />
      ) : null}

      {!loading && data ? (
        <Space direction="vertical" size="large" style={{ width: '100%' }}>
          <Card>
            <Space direction="vertical" size={8} style={{ width: '100%' }}>
              <Space align="center" wrap>
                <Typography.Title level={3} className="page-title" style={{ margin: 0 }}>
                  {data.batchName}
                </Typography.Title>
                <Tag color={STATUS_COLOR[data.status]}>{t(statusLabelKey(data.status))}</Tag>
                <Tag>{t('track.badge')}</Tag>
              </Space>
              <span className="muted">
                {data.clientCode ? `${t('track.clientLabel')}: ${data.clientCode} · ` : ''}
                {t('track.createdLabel')}: {dateTime(data.createdAt)}
              </span>
              <TrackSteps status={data.status} />
            </Space>
          </Card>

          <Row gutter={[16, 16]}>
            <Col xs={24} md={12} xl={6}>
              <Card size="small" title={t('track.paymentCard')}>
                <Space direction="vertical" size={4}>
                  <Statistic
                    title={t('track.totalCost')}
                    value={data.payment.totalCost}
                    precision={2}
                    suffix={data.payment.currency}
                    valueStyle={{ color: '#1677ff', fontWeight: 700 }}
                  />
                  <Statistic
                    title={t('track.prepayment')}
                    value={data.payment.prepayment}
                    precision={2}
                    suffix={data.payment.currency}
                  />
                  {data.payment.fullyPaid ? (
                    <Tag color="success">{t('track.fullyPaid')}</Tag>
                  ) : (
                    <Statistic
                      title={t('track.balanceDue')}
                      value={data.payment.balanceDue}
                      precision={2}
                      suffix={data.payment.currency}
                      valueStyle={{ color: '#cf1322', fontWeight: 700 }}
                    />
                  )}
                </Space>
              </Card>
            </Col>

            <Col xs={24} md={12} xl={6}>
              <Card size="small" title={t('analytics.weightsCard')}>
                <Space direction="vertical" size={4}>
                  <Statistic title={t('track.weightLabel')} value={data.totals.netWeightKg} precision={3} suffix={kg} />
                  <Statistic
                    title={t('track.grossWeightLabel')}
                    value={data.totals.grossWeightKg}
                    precision={3}
                    suffix={kg}
                  />
                  <Statistic
                    title={t('track.netVolumeLabel')}
                    value={data.totals.netVolumeCbm}
                    precision={4}
                    suffix={m3}
                  />
                  <Statistic
                    title={t('track.boxVolumeLabel')}
                    value={data.totals.boxVolumeCbm}
                    precision={4}
                    suffix={m3}
                  />
                  <span className="muted nowrap">
                    {t('track.packagesLabel')}: {data.totals.packagesReceived} / {data.totals.packagesExpected}
                  </span>
                </Space>
              </Card>
            </Col>

            <Col xs={24} xl={12}>
              <Card size="small" title={t('track.securityNote')}>
                <span className="muted">
                  {weightValue(data.totals.grossWeightKg, kg)} · {volumeValue(data.totals.boxVolumeCbm, m3)} ·{' '}
                  {moneyValue(data.payment.balanceDue, data.payment.currency)}
                </span>
              </Card>
            </Col>
          </Row>

          <TrackItemsTable items={data.items} />
          <TrackBoxesTable boxes={data.boxes} />
        </Space>
      ) : null}
    </div>
  );
}

/** Горизонтальная полоска статусов; отменённую партию показываем красной отметкой. */
function TrackSteps({ status }: { status: BatchStatus }) {
  const { t } = useTranslation();

  if (status === 'CANCELLED') {
    return <Alert type="error" showIcon message={t(statusLabelKey('CANCELLED'))} />;
  }

  const current = Math.max(TRACK_STEPS.indexOf(status), 0);

  return (
    <Steps
      size="small"
      current={current}
      items={TRACK_STEPS.map((value) => ({ title: t(statusLabelKey(value)) }))}
    />
  );
}
