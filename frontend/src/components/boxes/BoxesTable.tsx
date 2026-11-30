import { useMemo, useState } from 'react';
import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons';
import { App, Button, Card, Popconfirm, Space, Table, Tag, Tooltip } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { useTranslation } from 'react-i18next';
import { boxApi } from '../../api/box.api';
import { errorMessage } from '../../api/client';
import type { BatchResponse, CargoBoxResponse } from '../../api/types';
import { BULKY_DENSITY_THRESHOLD } from '../../constants/batch';
import { densityValue, moneyValue, volumeValue, weightValue } from '../../utils/format';
import { BoxFormModal } from './BoxFormModal';

interface BoxesTableProps {
  batch: BatchResponse;
  boxes: CargoBoxResponse[];
  loading: boolean;
  readOnly: boolean;
  onChanged(): void;
}

/**
 * Коробки карго: тип тарификации, тариф ($/кг или $/м³), габариты, объём и плотность.
 * Стоимость коробки сервер пересчитывает и распределяет по чистому весу (BY_WEIGHT)
 * или по чистому объёму позиций (BY_VOLUME).
 */
export function BoxesTable({ batch, boxes, loading, readOnly, onChanged }: BoxesTableProps) {
  const { message } = App.useApp();
  const { t } = useTranslation();
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<CargoBoxResponse | null>(null);

  const kg = t('units.kg');
  const m3 = t('units.m3');
  const kgPerM3 = t('units.kgPerM3');
  const cm = t('units.cm');

  const totals = useMemo(
    () => ({
      gross: boxes.reduce((sum, box) => sum + box.grossWeightKg, 0),
      net: boxes.reduce((sum, box) => sum + box.netWeightKg, 0),
      volume: boxes.reduce((sum, box) => sum + (box.volumeCbm ?? 0), 0),
      usd: boxes.reduce((sum, box) => sum + box.cargoCostUsd, 0),
      local: boxes.reduce((sum, box) => sum + box.cargoCostLocal, 0),
    }),
    [boxes],
  );

  const onRemove = async (boxId: number) => {
    try {
      await boxApi.remove(boxId);
      message.success(t('boxes.form.deleted'));
      onChanged();
    } catch (error) {
      message.error(errorMessage(error, t('boxes.form.deleteError')));
    }
  };

  const columns: ColumnsType<CargoBoxResponse> = [
    { title: t('boxes.columns.number'), dataIndex: 'boxNumber', width: 140 },
    {
      title: t('boxes.columns.gross'),
      dataIndex: 'grossWeightKg',
      width: 110,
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
      title: t('boxes.columns.billing'),
      dataIndex: 'billingType',
      width: 130,
      render: (_, box) => {
        const byVolume = box.billingType === 'BY_VOLUME';
        return (
          <Tag color={byVolume ? 'cyan' : 'blue'}>
            {t(byVolume ? 'boxes.tagBillingVolume' : 'boxes.tagBillingWeight')}
          </Tag>
        );
      },
    },
    {
      title: t('boxes.columns.tariff'),
      dataIndex: 'tariffUsd',
      width: 130,
      align: 'right',
      render: (value: number, box) => (
        <span className="nowrap">
          {moneyValue(value ?? box.tariffPerKgUsd)}
          <span className="muted"> / {box.billingType === 'BY_VOLUME' ? m3 : kg}</span>
        </span>
      ),
    },
    {
      title: t('boxes.columns.packing'),
      dataIndex: 'packingUsd',
      width: 110,
      align: 'right',
      render: (value: number) => moneyValue(value),
    },
    {
      title: t('boxes.columns.insurance'),
      dataIndex: 'insuranceUsd',
      width: 110,
      align: 'right',
      render: (value: number) => moneyValue(value),
    },
    {
      title: t('boxes.columns.freightUsd'),
      dataIndex: 'cargoCostUsd',
      width: 130,
      align: 'right',
      render: (value: number) => <span className="total-cell nowrap">{moneyValue(value)}</span>,
    },
    {
      title: t('boxes.columns.freightLocal'),
      dataIndex: 'cargoCostLocal',
      width: 150,
      align: 'right',
      render: (value: number) => (
        <span className="total-cell nowrap">{moneyValue(value, batch.localCurrency)}</span>
      ),
    },
    {
      title: t('boxes.columns.dimensions'),
      width: 150,
      render: (_, box) =>
        box.lengthCm && box.widthCm && box.heightCm
          ? `${box.lengthCm}×${box.widthCm}×${box.heightCm} ${cm}`
          : t('common.dash'),
    },
    {
      title: t('boxes.columns.volume', { unit: m3 }),
      dataIndex: 'volumeCbm',
      width: 130,
      align: 'right',
      render: (value: number) => <span className="volume-cell">{volumeValue(value, m3)}</span>,
    },
    {
      title: t('boxes.columns.density', { unit: kgPerM3 }),
      dataIndex: 'densityKgPerCbm',
      width: 150,
      align: 'right',
      render: (value: number, box) => {
        if (!box.volumeCbm || !box.densityKgPerCbm) {
          return (
            <Tooltip title={t('density.unknown')}>
              <span className="volume-cell">{t('common.dash')}</span>
            </Tooltip>
          );
        }
        const bulky = box.densityKgPerCbm < BULKY_DENSITY_THRESHOLD;
        return (
          <Tooltip
            title={t(bulky ? 'density.bulky' : 'density.heavy', { density: densityValue(value, ''), unit: kgPerM3 })}
          >
            <Tag color={bulky ? 'volcano' : 'green'} className="volume-cell">
              {densityValue(value, kgPerM3)}
            </Tag>
          </Tooltip>
        );
      },
    },
    {
      title: t('boxes.columns.items'),
      dataIndex: 'itemsCount',
      width: 100,
      align: 'right',
      render: (count: number) =>
        count > 0 ? (
          <Tag color="geekblue">{count}</Tag>
        ) : (
          <Tooltip title={t('boxes.emptyBoxTooltip')}>
            <Tag color="orange">0</Tag>
          </Tooltip>
        ),
    },
    {
      title: t('batches.columns.actions'),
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
            title={t('boxes.confirmDelete')}
            okText={t('common.delete')}
            cancelText={t('common.cancel')}
            okButtonProps={{ danger: true }}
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
      title={t('boxes.cardTitle', { total: boxes.length })}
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
          {t('boxes.add')}
        </Button>
      }
    >
      <Table<CargoBoxResponse>
        rowKey="id"
        columns={columns}
        dataSource={boxes}
        loading={loading}
        scroll={{ x: 1700 }}
        pagination={{ pageSize: 10, showSizeChanger: false }}
        locale={{ emptyText: t('boxes.empty') }}
        summary={() => (
          <Table.Summary fixed>
            <Table.Summary.Row>
              <Table.Summary.Cell index={0} colSpan={3}>
                {t('boxes.summary', {
                  gross: weightValue(totals.gross, kg),
                  net: weightValue(totals.net, kg),
                  volume: volumeValue(totals.volume, m3),
                })}
              </Table.Summary.Cell>
              <Table.Summary.Cell index={3} colSpan={4} />
              <Table.Summary.Cell index={7} align="right">
                <span className="total-cell nowrap">{moneyValue(totals.usd)}</span>
              </Table.Summary.Cell>
              <Table.Summary.Cell index={8} align="right">
                <span className="total-cell nowrap">{moneyValue(totals.local, batch.localCurrency)}</span>
              </Table.Summary.Cell>
              <Table.Summary.Cell index={9} />
              <Table.Summary.Cell index={10} align="right">
                <span className="volume-cell">{volumeValue(totals.volume, m3)}</span>
              </Table.Summary.Cell>
              <Table.Summary.Cell index={11} colSpan={3} />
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
