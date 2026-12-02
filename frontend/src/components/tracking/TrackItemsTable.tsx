import { Card, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { useTranslation } from 'react-i18next';
import type { PublicItem } from '../../api/types';
import { PhotoThumbs } from '../common/PhotoThumbs';
import { PackagesCell } from '../items/PackagesCell';
import { volumeValue, weightValue } from '../../utils/format';

/**
 * Таблица позиций на публичной странице заказа.
 *
 * Цен закупки, курсов и комиссий в этих данных нет — бэкенд отдаёт
 * урезанный DTO `PublicItemDto`, поэтому здесь только приёмка: название,
 * количество, места, вес/объём, коробка, трек по Китаю и фотофиксация.
 */
export function TrackItemsTable({ items }: { items: PublicItem[] }) {
  const { t } = useTranslation();
  const kg = t('units.kg');
  const m3 = t('units.m3');

  const columns: ColumnsType<PublicItem> = [
    {
      title: t('items.columns.name'),
      dataIndex: 'name',
      width: 240,
      render: (name: string, row) => (
        <Space direction="vertical" size={0}>
          <span style={{ fontWeight: 600 }}>{name}</span>
          {row.sku ? <span className="muted">{row.sku}</span> : null}
        </Space>
      ),
    },
    { title: t('items.columns.quantity'), dataIndex: 'quantity', width: 80, align: 'right' },
    {
      title: t('items.columns.packages'),
      dataIndex: 'packagesReceived',
      width: 110,
      align: 'center',
      render: (_, row) => <PackagesCell received={row.packagesReceived} expected={row.packagesExpected} />,
    },
    {
      title: t('items.columns.weight'),
      dataIndex: 'netWeightKg',
      width: 120,
      align: 'right',
      render: (value: number) => weightValue(value, kg),
    },
    {
      title: t('items.columns.netVolume', { unit: m3 }),
      dataIndex: 'netVolumeCbm',
      width: 130,
      align: 'right',
      render: (value: number) =>
        value ? <span className="volume-cell">{volumeValue(value, m3)}</span> : <span className="muted">{t('common.dash')}</span>,
    },
    {
      title: t('items.columns.box'),
      dataIndex: 'boxNumber',
      width: 120,
      render: (boxNumber: string | null) =>
        boxNumber ? <Tag color="geekblue">{boxNumber}</Tag> : <Tag>{t('items.notPacked')}</Tag>,
    },
    {
      title: t('items.columns.tracking'),
      dataIndex: 'chinaTrackingNo',
      width: 150,
      render: (value: string | null) => value ?? t('common.dash'),
    },
    {
      title: t('items.columns.photos'),
      dataIndex: 'photoUrls',
      width: 190,
      render: (urls: string[]) => <PhotoThumbs urls={urls} />,
    },
  ];

  return (
    <Card size="small" title={t('track.itemsCard', { total: items.length })}>
      <Table<PublicItem>
        rowKey={(row) => `${row.name}-${row.boxNumber ?? ''}-${row.chinaTrackingNo ?? ''}`}
        columns={columns}
        dataSource={items}
        pagination={{ pageSize: 10, showSizeChanger: false }}
        scroll={{ x: 1150 }}
        locale={{ emptyText: t('track.emptyItems') }}
      />
    </Card>
  );
}
