import { useMemo, useState } from 'react';
import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons';
import { App, Button, Card, Popconfirm, Space, Table, Tag, Tooltip } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { boxApi } from '../../api/box.api';
import { errorMessage } from '../../api/client';
import type { BatchResponse, CargoBoxResponse } from '../../api/types';
import { moneyValue, weightValue } from '../../utils/format';
import { BoxFormModal } from './BoxFormModal';

interface BoxesTableProps {
  batch: BatchResponse;
  boxes: CargoBoxResponse[];
  loading: boolean;
  readOnly: boolean;
  onChanged(): void;
}

/**
 * Коробки карго: тариф $/кг, упаковка и страховка.
 * Стоимость коробки сервер пересчитывает и распределяет по чистому весу позиций.
 */
export function BoxesTable({ batch, boxes, loading, readOnly, onChanged }: BoxesTableProps) {
  const { message } = App.useApp();
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<CargoBoxResponse | null>(null);

  const totals = useMemo(
    () => ({
      gross: boxes.reduce((sum, box) => sum + box.grossWeightKg, 0),
      net: boxes.reduce((sum, box) => sum + box.netWeightKg, 0),
      usd: boxes.reduce((sum, box) => sum + box.cargoCostUsd, 0),
      local: boxes.reduce((sum, box) => sum + box.cargoCostLocal, 0),
    }),
    [boxes],
  );

  const onRemove = async (boxId: number) => {
    try {
      await boxApi.remove(boxId);
      message.success('Коробка удалена, товары без карго пересчитаны');
      onChanged();
    } catch (error) {
      message.error(errorMessage(error, 'Не удалось удалить коробку'));
    }
  };

  const columns: ColumnsType<CargoBoxResponse> = [
    { title: 'Номер коробки', dataIndex: 'boxNumber', width: 160 },
    {
      title: 'Брутто',
      dataIndex: 'grossWeightKg',
      width: 110,
      align: 'right',
      render: (value: number) => weightValue(value),
    },
    {
      title: 'Чистый вес',
      dataIndex: 'netWeightKg',
      width: 120,
      align: 'right',
      render: (value: number) => weightValue(value),
    },
    {
      title: 'Тариф, $/кг',
      dataIndex: 'tariffPerKgUsd',
      width: 120,
      align: 'right',
      render: (value: number) => moneyValue(value),
    },
    {
      title: 'Упаковка, $',
      dataIndex: 'packingUsd',
      width: 120,
      align: 'right',
      render: (value: number) => moneyValue(value),
    },
    {
      title: 'Страховка, $',
      dataIndex: 'insuranceUsd',
      width: 120,
      align: 'right',
      render: (value: number) => moneyValue(value),
    },
    {
      title: 'Доставка, $',
      dataIndex: 'cargoCostUsd',
      width: 130,
      align: 'right',
      render: (value: number) => <span className="total-cell nowrap">{moneyValue(value)}</span>,
    },
    {
      title: 'Доставка, мест.',
      dataIndex: 'cargoCostLocal',
      width: 160,
      align: 'right',
      render: (value: number) => (
        <span className="total-cell nowrap">{moneyValue(value, batch.localCurrency)}</span>
      ),
    },
    {
      title: 'Габариты',
      width: 140,
      render: (_, box) =>
        box.lengthCm && box.widthCm && box.heightCm
          ? `${box.lengthCm}×${box.widthCm}×${box.heightCm} см`
          : '—',
    },
    {
      title: 'Позиций',
      dataIndex: 'itemsCount',
      width: 110,
      align: 'right',
      render: (count: number) =>
        count > 0 ? <Tag color="geekblue">{count}</Tag> : <Tooltip title="В коробке нет товаров — карго распределится по количеству"><Tag color="orange">0</Tag></Tooltip>,
    },
    {
      title: 'Действия',
      width: 120,
      fixed: 'right',
      render: (_, box) => (
        <Space>
          <Button
            size="small"
            icon={<EditOutlined />}
            disabled={readOnly}
            onClick={() => {
              setEditing(box);
              setModalOpen(true);
            }}
          />
          <Popconfirm
            title="Удалить коробку? Товары останутся без карго."
            okText="Удалить"
            cancelText="Отмена"
            onConfirm={() => void onRemove(box.id)}
          >
            <Button size="small" danger icon={<DeleteOutlined />} disabled={readOnly} />
          </Popconfirm>
        </Space>
      ),
    },
  ];

  return (
    <Card
      title={`Карго-коробки (${boxes.length})`}
      extra={
        <Button
          type="primary"
          icon={<PlusOutlined />}
          disabled={readOnly}
          onClick={() => {
            setEditing(null);
            setModalOpen(true);
          }}
        >
          Добавить коробку
        </Button>
      }
    >
      <Table<CargoBoxResponse>
        rowKey="id"
        columns={columns}
        dataSource={boxes}
        loading={loading}
        scroll={{ x: 1400 }}
        pagination={{ pageSize: 10, showSizeChanger: false }}
        locale={{ emptyText: 'Коробок нет: добавьте коробку и привяжите к ней товары' }}
        summary={() => (
          <Table.Summary fixed>
            <Table.Summary.Row>
              <Table.Summary.Cell index={0} colSpan={2}>
                Итого: брутто {weightValue(totals.gross)} · чистый {weightValue(totals.net)}
              </Table.Summary.Cell>
              <Table.Summary.Cell index={2} colSpan={4} />
              <Table.Summary.Cell index={6} align="right">
                <span className="total-cell nowrap">{moneyValue(totals.usd)}</span>
              </Table.Summary.Cell>
              <Table.Summary.Cell index={7} align="right">
                <span className="total-cell nowrap">{moneyValue(totals.local, batch.localCurrency)}</span>
              </Table.Summary.Cell>
              <Table.Summary.Cell index={8} colSpan={3} />
            </Table.Summary.Row>
          </Table.Summary>
        )}
      />

      <BoxFormModal
        open={modalOpen}
        box={editing}
        batch={batch}
        onClose={() => setModalOpen(false)}
        onSaved={onChanged}
      />
    </Card>
  );
}
