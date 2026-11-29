import { Card, Col, Row, Space, Statistic, Tag } from 'antd';
import type { BatchResponse } from '../../api/types';
import { STATUS_COLOR, STATUS_LABEL } from '../../constants/batch';
import { percentValue } from '../../utils/format';

interface SummaryCardsProps {
  batch: BatchResponse;
}

/**
 * Карточки курса валют и итоговой себестоимости.
 * Именно эти числа меняются при пересчёте CostCalculationService.
 */
export function SummaryCards({ batch }: SummaryCardsProps) {
  const { summary } = batch;
  const currency = batch.localCurrency;

  return (
    <Row gutter={[16, 16]}>
      <Col xs={24} md={12} xl={6}>
        <Card size="small" title="Курсы валют партии">
          <Space direction="vertical" size={4}>
            <Statistic title="1 CNY → мест." value={batch.rateCnyToLocal} precision={4} />
            <Statistic title="1 USD → мест." value={batch.rateUsdToLocal} precision={4} />
            <Statistic title="Кросс 1 CNY → USD" value={batch.cnyToUsdRate} precision={4} />
            <span className="muted">
              Комиссия байера: {percentValue(batch.commissionPercent)} · валюта: {currency}
            </span>
          </Space>
        </Card>
      </Col>

      <Col xs={24} md={12} xl={6}>
        <Card size="small" title="Из чего сложена себестоимость">
          <Space direction="vertical" size={4}>
            <Statistic title="Товар (CNY × курс)" value={summary.goodsCost} precision={2} suffix={currency} />
            <Statistic title="Доставка по Китаю" value={summary.chinaShippingCost} precision={2} suffix={currency} />
            <Statistic title="Комиссия байера" value={summary.buyerCommissionCost} precision={2} suffix={currency} />
            <Statistic title="Карго-доставка" value={summary.cargoCost} precision={2} suffix={currency} />
          </Space>
        </Card>
      </Col>

      <Col xs={24} md={12} xl={6}>
        <Card size="small" title="Полная себестоимость">
          <Space direction="vertical" size={4}>
            <Statistic
              title="Партия целиком"
              value={summary.totalCost}
              precision={2}
              suffix={currency}
              valueStyle={{ color: '#1677ff', fontWeight: 700 }}
            />
            <span className="muted">
              Позиций: {summary.itemsCount} · коробок: {summary.boxesCount}
            </span>
            <Tag color={STATUS_COLOR[batch.status]}>{STATUS_LABEL[batch.status]}</Tag>
          </Space>
        </Card>
      </Col>

      <Col xs={24} md={12} xl={6}>
        <Card size="small" title="Вес и тариф">
          <Space direction="vertical" size={4}>
            <Statistic title="Чистый вес товаров" value={summary.netWeightKg} precision={3} suffix="кг" />
            <Statistic title="Брутто по коробкам" value={summary.grossWeightKg} precision={3} suffix="кг" />
            <span className="muted">
              Карго делится между позициями пропорционально чистому весу.
              <br />
              Обновлено: {new Date(batch.updatedAt).toLocaleString('ru-RU')}
            </span>
          </Space>
        </Card>
      </Col>
    </Row>
  );
}
