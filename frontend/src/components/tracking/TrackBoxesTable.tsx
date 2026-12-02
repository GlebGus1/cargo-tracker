import { Card, Table } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { useTranslation } from 'react-i18next';
import type { PublicBox } from '../../api/types';
import { volumeValue, weightValue } from '../../utils/format';

/**
 * Коробки на публичной странице: габариты и вес для приёмки.
 * Тарифов, упаковки и страховки здесь нет — бэкенд их не отдаёт наружу.
 */
export function TrackBoxesTable({ boxes }: { boxes: PublicBox[] }) {
  const { t } = useTranslation();
  const kg = t('units.kg');
  const m3 = t('units.m3');

  const columns: ColumnsType<PublicBox> = [
    { title: t('boxes.columns.number'), dataIndex: 'boxNumber', width: 120 },
    {
      title: t('boxes.columns.gross'),
      dataIndex: 'grossWeightKg',
      width: 120,
      align: 'right',
      render: (value: number) => weightValue(value, kg),
    },
    {
      title: t('boxes.columns.net'),
      dataIndex: 'netWeightKg',
      width: 120,
      align: 'right',
      render: (value: number) => weightValue(value, kg),
    },
    {
      title: t('boxes.columns.dimensions'),
      dataIndex: 'dimensions',
      width: 160,
      render: (value: string | null) => value ?? t('common.dash'),
    },
    {
      title: t('boxes.columns.volume', { unit: m3 }),
      dataIndex: 'volumeCbm',
      width: 130,
      align: 'right',
      render: (value: number) =>
        value ? <span className="volume-cell">{volumeValue(value, m3)}</span> : <span className="muted">{t('common.dash')}</span>,
    },
    {
      title: t('boxes.columns.items'),
      dataIndex: 'itemsCount',
      width: 100,
      align: 'right',
    },
  ];

  return (
    <Card size="small" title={t('track.boxesCard', { total: boxes.length })}>
      <Table<PublicBox>
        rowKey={(row) => row.boxNumber}
        columns={columns}
        dataSource={boxes}
        pagination={{ pageSize: 10, showSizeChanger: false }}
        locale={{ emptyText: t('track.emptyBoxes') }}
      />
    </Card>
  );
}
