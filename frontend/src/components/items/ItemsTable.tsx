import { useCallback, useMemo, useState } from 'react';
import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons';
import { App, Button, Card, Popconfirm, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { itemApi } from '../../api/item.api';
import { errorMessage } from '../../api/client';
import type { BatchItemResponse, BatchResponse, CargoBoxResponse } from '../../api/types';
import { ExportButton } from '../batch/ExportButton';
import { ItemFormModal } from './ItemFormModal';
import { moneyValue, weightValue } from '../../utils/format';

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
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<BatchItemResponse | null>(null);

  const totals = useMemo(
    () => ({
      cost: items.reduce((sum, item) => sum + item.totalCostLocal, 0),
      cargo: items.reduce((sum, item) => sum + item.cargoCostPerUnitLocal * item.quantity, 0),
      weight: items.reduce((sum, item) => sum + item.netWeightKg, 0),
    }),
    [items],
  );

  const onRemove = useCallback(
    async (itemId: number) => {
      try {
        await itemApi.remove(itemId);
        message.success('Позиция удалена, партия пересчитана');
        onChanged();
      } catch (error) {
        message.error(errorMessage(error, 'Не удалось удалить позицию'));
      }
    },
    [message, onChanged],
  );

  const columns: ColumnsType<BatchItemResponse> = [
    {
      title: 'Товар',
      dataIndex: 'name',
      width: 220,
      render: (name: string, row) => (
        <Space direction="vertical" size={0}>
          <span style={{ fontWeight: 600 }}>{name}</span>
          {row.sku ? <span className="muted">{row.sku}</span> : null}
        </Space>
      ),
    },
    { title: 'Кол-во', dataIndex: 'quantity', width: 80, align: 'right' },
    {
      title: 'Цена, ¥',
      dataIndex: 'unitPriceCny',
      width: 110,
      align: 'right',
      render: (value: number) => moneyValue(value),
    },
    {
      title: 'Доставка КНР, ¥',
      dataIndex: 'chinaShippingCny',
      width: 130,
      align: 'right',
      render: (value: number) => moneyValue(value),
    },
    {
      title: 'Вес 1 шт',
      dataIndex: 'weightKgPerUnit',
      width: 100,
      align: 'right',
      render: (value: number) => weightValue(value),
    },
    {
      title: 'Коробка',
      dataIndex: 'boxNumber',
      width: 130,
      render: (boxNumber: string | null) =>
        boxNumber ? <Tag color="geekblue">{boxNumber}</Tag> : <Tag>не упакован</Tag>,
    },
    {
      title: 'Трек КНР',
      dataIndex: 'chinaTrackingNo',
      width: 150,
      render: (value: string | null) => value ?? '—',
    },
    {
      title: 'Карго / шт',
      dataIndex: 'cargoCostPerUnitLocal',
      width: 130,
      align: 'right',
      render: (value: number) => moneyValue(value, batch.localCurrency),
    },
    {
      title: 'Себестоимость / шт',
      dataIndex: 'costPerUnitLocal',
      width: 160,
      align: 'right',
      render: (value: number) => (
        <span className="total-cell nowrap">{moneyValue(value, batch.localCurrency)}</span>
      ),
    },
    {
      title: 'Итого позиции',
      dataIndex: 'totalCostLocal',
      width: 160,
      align: 'right',
      render: (value: number) => (
        <span className="total-cell nowrap">{moneyValue(value, batch.localCurrency)}</span>
      ),
    },
    {
      title: 'Действия',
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
            title="Удалить позицию?"
            okText="Удалить"
            cancelText="Отмена"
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
      title={`Товары партии (${items.length})`}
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
            Добавить товар
          </Button>
        </Space>
      }
    >
      <Table<BatchItemResponse>
        rowKey="id"
        columns={columns}
        dataSource={items}
        loading={loading}
        scroll={{ x: 1500 }}
        pagination={{ pageSize: 15, showSizeChanger: false }}
        locale={{ emptyText: 'Добавьте товары: цена в юанях, количество и вес одной штуки' }}
        summary={() => (
          <Table.Summary fixed>
            <Table.Summary.Row>
              <Table.Summary.Cell index={0} colSpan={7}>
                Итого: вес {weightValue(totals.weight)}, карго {moneyValue(totals.cargo, batch.localCurrency)}
              </Table.Summary.Cell>
              <Table.Summary.Cell index={7} align="right">
                {moneyValue(totals.cargo, batch.localCurrency)}
              </Table.Summary.Cell>
              <Table.Summary.Cell index={8} />
              <Table.Summary.Cell index={9} align="right">
                <span className="total-cell nowrap">{moneyValue(totals.cost, batch.localCurrency)}</span>
              </Table.Summary.Cell>
              <Table.Summary.Cell index={10} />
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
