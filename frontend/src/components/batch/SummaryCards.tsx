import { Card, Col, Row, Space, Statistic, Tag } from 'antd';
import { useTranslation } from 'react-i18next';
import type { BatchResponse } from '../../api/types';
import { STATUS_COLOR, statusLabelKey } from '../../constants/batch';
import { formatDateTime, percentValue } from '../../utils/format';

interface SummaryCardsProps {
  batch: BatchResponse;
  /** Сумма мест по всем позициям партии (принято / ожидается). */
  packages?: { received: number; expected: number };
}

/**
 * Карточки курса валют и итоговой себестоимости.
 * Именно эти числа меняются при пересчёте CostCalculationService.
 */
export function SummaryCards({ batch, packages }: SummaryCardsProps) {
  const { t } = useTranslation();
  const { summary } = batch;
  const currency = batch.localCurrency;
  const kg = t('units.kg');

  return (
    <Row gutter={[16, 16]}>
      <Col xs={24} md={12} xl={6}>
        <Card size="small" title={t('batch.summary.ratesCard')}>
          <Space direction="vertical" size={4}>
            <Statistic title={t('batch.summary.rateCny')} value={batch.rateCnyToLocal} precision={4} />
            <Statistic title={t('batch.summary.rateUsd')} value={batch.rateUsdToLocal} precision={4} />
            <Statistic title={t('batch.summary.cross')} value={batch.cnyToUsdRate} precision={4} />
            <span className="muted">
              {t('batch.summary.commissionLine', {
                percent: percentValue(batch.commissionPercent),
                currency,
              })}
            </span>
          </Space>
        </Card>
      </Col>

      <Col xs={24} md={12} xl={6}>
        <Card size="small" title={t('batch.summary.structureCard')}>
          <Space direction="vertical" size={4}>
            <Statistic title={t('batch.summary.goods')} value={summary.goodsCost} precision={2} suffix={currency} />
            <Statistic title={t('batch.summary.chinaShipping')} value={summary.chinaShippingCost} precision={2} suffix={currency} />
            <Statistic title={t('batch.summary.commission')} value={summary.buyerCommissionCost} precision={2} suffix={currency} />
            <Statistic title={t('batch.summary.cargo')} value={summary.cargoCost} precision={2} suffix={currency} />
          </Space>
        </Card>
      </Col>

      <Col xs={24} md={12} xl={6}>
        <Card size="small" title={t('batch.summary.totalCard')}>
          <Space direction="vertical" size={4}>
            <Statistic
              title={t('batch.summary.totalBatch')}
              value={summary.totalCost}
              precision={2}
              suffix={currency}
              valueStyle={{ color: '#1677ff', fontWeight: 700 }}
            />
            <span className="muted">
              {t('batch.summary.countsLine', { items: summary.itemsCount, boxes: summary.boxesCount })}
            </span>
            {packages ? (
              <span className="muted">
                {t('batch.summary.packagesLine', {
                  received: packages.received,
                  expected: packages.expected,
                })}
              </span>
            ) : null}
            <Tag color={STATUS_COLOR[batch.status]}>{t(statusLabelKey(batch.status))}</Tag>
          </Space>
        </Card>
      </Col>

      <Col xs={24} md={12} xl={6}>
        <Card size="small" title={t('batch.summary.volumeCard')}>
          <Space direction="vertical" size={4}>
            <Statistic title={t('batch.summary.netWeight')} value={summary.netWeightKg} precision={3} suffix={kg} />
            <Statistic title={t('batch.summary.grossWeight')} value={summary.grossWeightKg} precision={3} suffix={kg} />
            <Statistic title={t('batch.summary.netVolume')} value={summary.netVolumeCbm} precision={4} suffix={t('units.m3')} />
            <Statistic title={t('batch.summary.boxVolume')} value={summary.boxVolumeCbm} precision={4} suffix={t('units.m3')} />
            <span className="muted">
              {t('batch.summary.formulaHint')}
              <br />
              {t('batch.summary.updatedAt', { date: formatDateTime(batch.updatedAt) })}
            </span>
          </Space>
        </Card>
      </Col>

      <Col xs={24} md={12} xl={6}>
        <Card size="small" title={t('batch.summary.paymentsCard')}>
          <Space direction="vertical" size={4}>
            {batch.clientCode ? (
              <span className="muted nowrap">{t('batch.detail.clientCode', { code: batch.clientCode })}</span>
            ) : null}
            <Statistic title={t('batch.summary.prepayment')} value={batch.prepaymentLocal} precision={2} suffix={currency} />
            {batch.balanceDue > 0 ? (
              <Statistic
                title={t('batch.summary.balanceDue')}
                value={batch.balanceDue}
                precision={2}
                suffix={currency}
                valueStyle={{ color: '#cf1322', fontWeight: 700 }}
              />
            ) : (
              <Tag color="success">{t('batch.summary.fullyPaid')}</Tag>
            )}
          </Space>
        </Card>
      </Col>
    </Row>
  );
}
