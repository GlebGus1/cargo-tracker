import { useEffect, useMemo, useState } from 'react';
import { Alert, App, Form, Input, InputNumber, Modal, Space } from 'antd';
import { boxApi } from '../../api/box.api';
import { errorMessage } from '../../api/client';
import type { BatchResponse, CargoBoxRequestPayload, CargoBoxResponse } from '../../api/types';
import { moneyValue } from '../../utils/format';
import { applyFieldErrors } from '../../utils/formErrors';

interface BoxFormModalProps {
  open: boolean;
  box: CargoBoxResponse | null;
  batch: BatchResponse;
  onClose(): void;
  onSaved(): void;
}

interface BoxFormValues {
  boxNumber: string;
  grossWeightKg: number;
  tariffPerKgUsd: number;
  packingUsd: number;
  insuranceUsd: number;
  lengthCm?: number | null;
  widthCm?: number | null;
  heightCm?: number | null;
}

const DEFAULT_VALUES: BoxFormValues = {
  boxNumber: '',
  grossWeightKg: 0,
  tariffPerKgUsd: 4,
  packingUsd: 0,
  insuranceUsd: 0,
  lengthCm: null,
  widthCm: null,
  heightCm: null,
};

export function BoxFormModal({ open, box, batch, onClose, onSaved }: BoxFormModalProps) {
  const { message } = App.useApp();
  const [form] = Form.useForm<BoxFormValues>();
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!open) {
      return;
    }
    form.setFieldsValue(
      box
        ? {
            boxNumber: box.boxNumber,
            grossWeightKg: box.grossWeightKg,
            tariffPerKgUsd: box.tariffPerKgUsd,
            packingUsd: box.packingUsd,
            insuranceUsd: box.insuranceUsd,
            lengthCm: box.lengthCm,
            widthCm: box.widthCm,
            heightCm: box.heightCm,
          }
        : { ...DEFAULT_VALUES, boxNumber: `BOX-${String((batch.boxesCount ?? 0) + 1).padStart(3, '0')}` },
    );
  }, [open, box, batch.boxesCount, form]);

  const gross = Form.useWatch('grossWeightKg', form);
  const tariff = Form.useWatch('tariffPerKgUsd', form);
  const packing = Form.useWatch('packingUsd', form);
  const insurance = Form.useWatch('insuranceUsd', form);

  const preview = useMemo(() => {
    const usd = Number(gross ?? 0) * Number(tariff ?? 0) + Number(packing ?? 0) + Number(insurance ?? 0);
    return {
      usd,
      local: usd * Number(batch.rateUsdToLocal),
    };
  }, [gross, tariff, packing, insurance, batch.rateUsdToLocal]);

  const onFinish = async (values: BoxFormValues) => {
    setSaving(true);
    try {
      const payload: CargoBoxRequestPayload = {
        boxNumber: values.boxNumber.trim(),
        grossWeightKg: Number(values.grossWeightKg ?? 0),
        tariffPerKgUsd: Number(values.tariffPerKgUsd ?? 0),
        packingUsd: Number(values.packingUsd ?? 0),
        insuranceUsd: Number(values.insuranceUsd ?? 0),
        lengthCm: values.lengthCm ?? null,
        widthCm: values.widthCm ?? null,
        heightCm: values.heightCm ?? null,
      };
      if (box) {
        await boxApi.update(box.id, payload);
      } else {
        await boxApi.create(batch.id, payload);
      }
      message.success('Коробка сохранена, себестоимость товаров пересчитана');
      onSaved();
      onClose();
    } catch (error) {
      applyFieldErrors(form, error);
      message.error(errorMessage(error, 'Не удалось сохранить коробку'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      title={box ? `Коробка «${box.boxNumber}»` : 'Новая карго-коробка'}
      onCancel={onClose}
      onOk={() => form.submit()}
      okText="Сохранить"
      cancelText="Отмена"
      confirmLoading={saving}
      width={560}
    >
      <Form<BoxFormValues> form={form} layout="vertical" initialValues={DEFAULT_VALUES} onFinish={onFinish}>
        <Form.Item name="boxNumber" label="Номер коробки" rules={[{ required: true, message: 'Укажите номер' }]}>
          <Input placeholder="BOX-001" maxLength={60} />
        </Form.Item>

        <Form.Item
          name="grossWeightKg"
          label="Вес брутто, кг"
          tooltip="Вес коробки с упаковкой — по нему считается тариф"
          rules={[{ required: true, message: 'Укажите вес брутто' }]}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={0.5} precision={3} />
        </Form.Item>

        <Form.Item
          name="tariffPerKgUsd"
          label="Тариф карго, $ за кг"
          rules={[{ required: true, message: 'Укажите тариф' }]}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={0.1} precision={4} />
        </Form.Item>

        <Form.Item name="packingUsd" label="Упаковка, $" rules={[{ required: true }]}>
          <InputNumber style={{ width: '100%' }} min={0} step={1} precision={4} />
        </Form.Item>

        <Form.Item name="insuranceUsd" label="Страховка, $" rules={[{ required: true }]}>
          <InputNumber style={{ width: '100%' }} min={0} step={1} precision={4} />
        </Form.Item>

        <Form.Item label="Габариты, см (необязательно)">
          <Space.Compact block>
            <Form.Item name="lengthCm" noStyle>
              <InputNumber style={{ width: '33%' }} min={0} placeholder="Дл" precision={2} />
            </Form.Item>
            <Form.Item name="widthCm" noStyle>
              <InputNumber style={{ width: '33%' }} min={0} placeholder="Шир" precision={2} />
            </Form.Item>
            <Form.Item name="heightCm" noStyle>
              <InputNumber style={{ width: '34%' }} min={0} placeholder="Выс" precision={2} />
            </Form.Item>
          </Space.Compact>
        </Form.Item>

        <Alert
          type="info"
          showIcon
          message={`Стоимость доставки коробки: ${moneyValue(preview.usd)} $ = ${moneyValue(preview.local, batch.localCurrency)}`}
          description="Формула: вес брутто × тариф + упаковка + страховка. Эта сумма делится между товарами коробки пропорционально их чистому весу."
        />
      </Form>
    </Modal>
  );
}
