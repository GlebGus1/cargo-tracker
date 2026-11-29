import { useEffect, useMemo, useState } from 'react';
import { Alert, App, Form, Input, InputNumber, Modal, Select } from 'antd';
import { itemApi } from '../../api/item.api';
import { errorMessage } from '../../api/client';
import type { BatchItemRequestPayload, BatchItemResponse, BatchResponse, CargoBoxResponse } from '../../api/types';
import { moneyValue, weightValue } from '../../utils/format';
import { applyFieldErrors } from '../../utils/formErrors';

interface ItemFormModalProps {
  open: boolean;
  item: BatchItemResponse | null;
  batch: BatchResponse;
  boxes: CargoBoxResponse[];
  onClose(): void;
  onSaved(): void;
}

interface ItemFormValues {
  name: string;
  sku?: string | null;
  unitPriceCny: number;
  quantity: number;
  chinaShippingCny: number;
  weightKgPerUnit: number;
  chinaTrackingNo?: string | null;
  comment?: string | null;
  boxId?: number | null;
}

const DEFAULT_VALUES: ItemFormValues = {
  name: '',
  sku: '',
  unitPriceCny: 0,
  quantity: 1,
  chinaShippingCny: 0,
  weightKgPerUnit: 0,
  chinaTrackingNo: '',
  comment: '',
  boxId: null,
};

export function ItemFormModal({ open, item, batch, boxes, onClose, onSaved }: ItemFormModalProps) {
  const { message } = App.useApp();
  const [form] = Form.useForm<ItemFormValues>();
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!open) {
      return;
    }
    form.setFieldsValue(
      item
        ? {
            name: item.name,
            sku: item.sku ?? '',
            unitPriceCny: item.unitPriceCny,
            quantity: item.quantity,
            chinaShippingCny: item.chinaShippingCny,
            weightKgPerUnit: item.weightKgPerUnit,
            chinaTrackingNo: item.chinaTrackingNo ?? '',
            comment: item.comment ?? '',
            boxId: item.boxId,
          }
        : { ...DEFAULT_VALUES, boxId: boxes.length === 1 ? boxes[0].id : null },
    );
  }, [open, item, boxes, form]);

  const unitPrice = Form.useWatch('unitPriceCny', form);
  const quantity = Form.useWatch('quantity', form);
  const chinaShipping = Form.useWatch('chinaShippingCny', form);
  const preview = useMemo(
    () => buildPreview(batch, unitPrice, quantity, chinaShipping),
    [batch, unitPrice, quantity, chinaShipping],
  );

  const onFinish = async (values: ItemFormValues) => {
    setSaving(true);
    try {
      const payload: BatchItemRequestPayload = {
        name: values.name.trim(),
        sku: values.sku?.trim() || null,
        unitPriceCny: Number(values.unitPriceCny ?? 0),
        quantity: Number(values.quantity ?? 1),
        chinaShippingCny: Number(values.chinaShippingCny ?? 0),
        weightKgPerUnit: Number(values.weightKgPerUnit ?? 0),
        chinaTrackingNo: values.chinaTrackingNo?.trim() || null,
        comment: values.comment?.trim() || null,
        boxId: values.boxId ?? null,
      };
      if (item) {
        await itemApi.update(item.id, payload);
      } else {
        await itemApi.create(batch.id, payload);
      }
      message.success('Позиция сохранена, себестоимость пересчитана');
      onSaved();
      onClose();
    } catch (error) {
      applyFieldErrors(form, error);
      message.error(errorMessage(error, 'Не удалось сохранить позицию'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      title={item ? `Товар «${item.name}»` : 'Новая товарная позиция'}
      onCancel={onClose}
      onOk={() => form.submit()}
      okText="Сохранить"
      cancelText="Отмена"
      confirmLoading={saving}
      width={640}
    >
      <Form<ItemFormValues> form={form} layout="vertical" initialValues={DEFAULT_VALUES} onFinish={onFinish}>
        <Form.Item name="name" label="Название товара" rules={[{ required: true, message: 'Укажите название' }]}>
          <Input placeholder="Чехол на телефон, силикон" maxLength={200} />
        </Form.Item>

        <Form.Item name="sku" label="Артикул / ссылка на 1688 или Taobao">
          <Input placeholder="1688: 6712345678" maxLength={120} />
        </Form.Item>

        <Form.Item
          name="unitPriceCny"
          label="Цена за 1 шт., CNY (юани)"
          rules={[{ required: true, message: 'Укажите цену' }]}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={0.1} precision={4} />
        </Form.Item>

        <Form.Item
          name="quantity"
          label="Количество, шт"
          rules={[{ required: true, message: 'Укажите количество' }]}
        >
          <InputNumber style={{ width: '100%' }} min={1} precision={0} />
        </Form.Item>

        <Form.Item
          name="chinaShippingCny"
          label="Доставка по Китаю, CNY (за всю позицию)"
          tooltip="От продавца до склада байера. 0, если продавец везёт бесплатно"
          rules={[{ required: true, message: 'Укажите стоимость доставки (0, если нет)'}]}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={1} precision={4} />
        </Form.Item>

        <Form.Item
          name="weightKgPerUnit"
          label="Вес 1 шт., кг (нетто)"
          tooltip="По этому весу коробка карго «размазывается» по позициям"
          rules={[{ required: true, message: 'Укажите вес одной штуки' }]}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={0.01} precision={6} />
        </Form.Item>

        <Form.Item name="boxId" label="Коробка карго">
          <Select
            allowClear
            placeholder="Не упакован"
            options={boxes.map((box) => ({
              value: box.id,
              label: `${box.boxNumber} · ${weightValue(box.grossWeightKg)} брутто`,
            }))}
          />
        </Form.Item>

        <Form.Item name="chinaTrackingNo" label="Трек-номер доставки по Китаю">
          <Input placeholder="YT7612..." maxLength={80} />
        </Form.Item>

        <Form.Item name="comment" label="Комментарий">
          <Input.TextArea rows={2} maxLength={500} />
        </Form.Item>

        {preview ? (
          <Alert
            type="info"
            showIcon
            message={`Оценка себестоимости 1 шт. без карго: ${moneyValue(preview, batch.localCurrency)}`}
            description="Точное число посчитает сервер: он добавит долю карго-коробки по чистому весу."
          />
        ) : null}
      </Form>
    </Modal>
  );
}

/** Прикидка «на лету»: товар + доставка КНР + комиссия, без учёта карго. */
function buildPreview(
  batch: BatchResponse,
  unitPrice: number | null | undefined,
  quantity: number | null | undefined,
  chinaShipping: number | null | undefined,
): number | null {
  if (unitPrice == null || quantity == null) {
    return null;
  }
  const qty = Number(quantity) > 0 ? Number(quantity) : 1;
  const commissionFactor = 1 + Number(batch.commissionPercent ?? 0) / 100;
  const perUnitCny = (Number(unitPrice) + Number(chinaShipping ?? 0) / qty) * commissionFactor;
  return perUnitCny * Number(batch.rateCnyToLocal);
}
