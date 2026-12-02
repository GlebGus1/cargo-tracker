import { useCallback, useMemo, useState } from 'react';
import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons';
import { App, Button, Card, Popconfirm, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { useTranslation } from 'react-i18next';
import { itemApi } from '../../api/item.api';
import { errorMessage } from '../../api/client';
import type { BatchItemResponse, BatchResponse, CargoBoxResponse } from '../../api/types';
import { ExportButton } from '../batch/ExportButton';
import { ItemFormModal } from './ItemFormModal';
import { ItemPhotoCell } from './ItemPhotoCell';
import { PackagesCell } from './PackagesCell';
import { moneyValue, volumeValue, weightValue } from '../../utils/format';

interface ItemsTableProps {
  batch: BatchResponse;
  items: BatchItemResponse[];
  boxes: CargoBoxResponse[];
  loading: boolean;
  readOnly: boolean;
  onChanged(): void;
}

export function ItemsTable({ batch, items, boxes, loading, readOnly, onChanged }: ItemsTableProps) {
  const { message } = App.useApp();
  const { t } = useTranslation();
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<BatchItemResponse | null>(null);

  const kg = t('units.kg');
  const m3 = t('units.m3');

  const totals = useMemo(
    () => ({
      cost: items.reduce((sum, item) => sum + item.totalCostLocal, 0),
      cargo: items.reduce((sum, item) => sum + item.cargoCostPerUnitLocal * item.quantity, 0),
      weight: items.reduce((sum, item) => sum + item.netWeightKg, 0),
      volume: items.reduce((sum, item) => sum + (item.netVolumeCbm ?? 0), 0),
      packagesReceived: items.reduce((sum, item) => sum + (item.packagesReceived ?? 0), 0),
      packagesExpected: items.reduce((sum, item) => sum + (item.packagesExpected ?? 0), 0),
    }),
    [items],
  );

  const onRemove = useCallback(
    async (itemId: number) => {
      try {
        await itemApi.remove(itemId);
        message.success(t('items.form.deleted'));
        onChanged();
      } catch (error) {
        message.error(errorMessage(error, t('items.form.deleteError')));
      }
    },
    [message, onChanged, t],
  );

  const columns: ColumnsType<BatchItemResponse> = [
    {
      title: t('items.columns.photos'),
      dataIndex: 'photoUrls',
      width: 190,
      render: (_, row) => <ItemPhotoCell item={row} readOnly={readOnly} onChanged={onChanged} />,
    },
    {
      title: t('items.columns.name'),
      dataIndex: 'name',
      width: 220,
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
      title: t('items.columns.price', { unit: t('units.cny') }),
      dataIndex: 'unitPriceCny',
      width: 110,
      align: 'right',
      render: (value: number) => moneyValue(value),
    },
    {
      title: t('items.columns.chinaShipping', { unit: t('units.cny') }),
      dataIndex: 'chinaShippingCny',
      width: 130,
      align: 'right',
      render: (value: number) => moneyValue(value),
    },
    {
      title: t('items.columns.weight'),
      dataIndex: 'weightKgPerUnit',
      width: 110,
      align: 'right',
      render: (value: number) => weightValue(value, kg),
    },
    {
      title: t('items.columns.unitVolume', { unit: m3 }),
      dataIndex: 'unitVolumeCbm',
      width: 130,
      align: 'right',
      render: (value: number) =>
        value ? <span className="volume-cell">{volumeValue(value, m3)}</span> : <span className="muted">{t('common.dash')}</span>,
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
      width: 130,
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
      title: t('items.columns.cargoPerUnit'),
      dataIndex: 'cargoCostPerUnitLocal',
      width: 130,
      align: 'right',
      render: (value: number) => moneyValue(value, batch.localCurrency),
    },
    {
      title: t('items.columns.costPerUnit'),
      dataIndex: 'costPerUnitLocal',
      width: 160,
      align: 'right',
      render: (value: number) => (
        <span className="total-cell nowrap">{moneyValue(value, batch.localCurrency)}</span>
      ),
    },
    {
      title: t('items.columns.total'),
      dataIndex: 'totalCostLocal',
      width: 160,
      align: 'right',
      render: (value: number) => (
        <span className="total-cell nowrap">{moneyValue(value, batch.localCurrency)}</span>
      ),
    },
    {
      title: t('batches.columns.actions'),
      width: 120,
      fixed: 'right',
      render: (_, row) => (
        <Space>
          <Button
            size="small"
            icon={<EditOutlined />}
            disabled={readOnly}
            onClick={() => {
              setEditing(row);
              setModalOpen(true);
            }}
          />
          <Popconfirm
            title={t('items.confirmDelete')}
            okText={t('common.delete')}
            cancelText={t('common.cancel')}
            okButtonProps={{ danger: true }}
            onConfirm={() => void onRemove(row.id)}
          >
            <Button size="small" danger icon={<DeleteOutlined />} disabled={readOnly} />
          </Popconfirm>
        </Space>
      ),
    },
  ];

  return (
    <Card
      title={t('items.cardTitle', { total: items.length })}
      extra={
        <Space>
          <ExportButton batchId={batch.id} type="default" />
          <Button
            type="primary"
            icon={<PlusOutlined />}
            disabled={readOnly}
            onClick={() => {
              setEditing(null);
              setModalOpen(true);
            }}
          >
            {t('items.add')}
          </Button>
        </Space>
      }
    >
      <Table<BatchItemResponse>
        rowKey="id"
        columns={columns}
        dataSource={items}
        loading={loading}
        scroll={{ x: 1950 }}
        pagination={{ pageSize: 15, showSizeChanger: false }}
        locale={{ emptyText: t('items.empty') }}
        summary={() => (
          <Table.Summary fixed>
            <Table.Summary.Row>
              <Table.Summary.Cell index={0} colSpan={11}>
                {t('items.summary', {
                  packages: `${totals.packagesReceived} / ${totals.packagesExpected}`,
                  weight: weightValue(totals.weight, kg),
                  volume: volumeValue(totals.volume, m3),
                  cargo: moneyValue(totals.cargo, batch.localCurrency),
                })}
              </Table.Summary.Cell>
              <Table.Summary.Cell index={11} align="right">
                {moneyValue(totals.cargo, batch.localCurrency)}
              </Table.Summary.Cell>
              <Table.Summary.Cell index={12} />
              <Table.Summary.Cell index={13} align="right">
                <span className="total-cell nowrap">{moneyValue(totals.cost, batch.localCurrency)}</span>
              </Table.Summary.Cell>
              <Table.Summary.Cell index={14} />
            </Table.Summary.Row>
          </Table.Summary>
        )}
      />

      <ItemFormModal
        open={modalOpen}
        item={editing}
        batch={batch}
        boxes={boxes}
        onClose={() => setModalOpen(false)}
        onSaved={onChanged}
      />
    </Card>
  );
}
