import { useEffect, useMemo, useState } from 'react';
import { Alert, App, Col, Form, Input, InputNumber, Modal, Row, Select } from 'antd';
import { useTranslation } from 'react-i18next';
import { itemApi } from '../../api/item.api';
import { errorMessage } from '../../api/client';
import type { BatchItemRequestPayload, BatchItemResponse, BatchResponse, CargoBoxResponse } from '../../api/types';
import { billingLabelKey } from '../../constants/batch';
import { moneyValue, volumeValue, weightValue } from '../../utils/format';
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
  unitVolumeCbm?: number | null;
  chinaTrackingNo?: string | null;
  comment?: string | null;
  boxId?: number | null;
  packagesExpected?: number | null;
  packagesReceived?: number | null;
}

const DEFAULT_VALUES: ItemFormValues = {
  name: '',
  sku: '',
  unitPriceCny: 0,
  quantity: 1,
  chinaShippingCny: 0,
  weightKgPerUnit: 0,
  unitVolumeCbm: null,
  chinaTrackingNo: '',
  comment: '',
  boxId: null,
  packagesExpected: 1,
  packagesReceived: 1,
};

export function ItemFormModal({ open, item, batch, boxes, onClose, onSaved }: ItemFormModalProps) {
  const { message } = App.useApp();
  const { t } = useTranslation();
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
            unitVolumeCbm: item.unitVolumeCbm || null,
            chinaTrackingNo: item.chinaTrackingNo ?? '',
            comment: item.comment ?? '',
            boxId: item.boxId,
            packagesExpected: item.packagesExpected || 1,
            packagesReceived: item.packagesReceived || 0,
          }
        : { ...DEFAULT_VALUES, boxId: boxes.length === 1 ? boxes[0].id : null },
    );
  }, [open, item, boxes, form]);

  const unitPrice = Form.useWatch('unitPriceCny', form);
  const quantity = Form.useWatch('quantity', form);
  const packagesExpected = Form.useWatch('packagesExpected', form);
  const packagesReceived = Form.useWatch('packagesReceived', form);
  const chinaShipping = Form.useWatch('chinaShippingCny', form);
  const unitVolume = Form.useWatch('unitVolumeCbm', form);
  const boxId = Form.useWatch('boxId', form);
  const preview = useMemo(
    () => buildPreview(batch, unitPrice, quantity, chinaShipping),
    [batch, unitPrice, quantity, chinaShipping],
  );
  const selectedBox = boxes.find((box) => box.id === boxId);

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
        unitVolumeCbm: numberOrNull(values.unitVolumeCbm),
        chinaTrackingNo: values.chinaTrackingNo?.trim() || null,
        comment: values.comment?.trim() || null,
        boxId: values.boxId ?? null,
        packagesExpected: intOrNull(values.packagesExpected),
        packagesReceived: intOrNull(values.packagesReceived),
      };
      if (item) {
        await itemApi.update(item.id, payload);
      } else {
        await itemApi.create(batch.id, payload);
      }
      message.success(t('items.form.saved'));
      onSaved();
      onClose();
    } catch (error) {
      applyFieldErrors(form, error);
      message.error(errorMessage(error, t('items.form.saveError')));
    } finally {
      setSaving(false);
    }
  };

  const kg = t('units.kg');
  const m3 = t('units.m3');
  const qty = Number(quantity ?? 0);
  const netVolume = Number(unitVolume ?? 0) * (qty > 0 ? qty : 0);

  return (
    <Modal
      open={open}
      title={item ? t('items.form.titleEdit', { name: item.name }) : t('items.form.titleNew')}
      onCancel={onClose}
      onOk={() => form.submit()}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      confirmLoading={saving}
      width={640}
    >
      <Form<ItemFormValues> form={form} layout="vertical" initialValues={DEFAULT_VALUES} onFinish={onFinish}>
        <Form.Item
          name="name"
          label={t('items.form.name')}
          rules={[{ required: true, message: t('validation.nameRequired') }]}
        >
          <Input placeholder={t('items.form.namePlaceholder')} maxLength={200} />
        </Form.Item>

        <Form.Item name="sku" label={t('items.form.sku')}>
          <Input placeholder={t('items.form.skuPlaceholder')} maxLength={120} />
        </Form.Item>

        <Form.Item
          name="unitPriceCny"
          label={t('items.form.price')}
          rules={[{ required: true, message: t('validation.priceRequired') }]}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={0.1} precision={4} />
        </Form.Item>

        <Form.Item
          name="quantity"
          label={t('items.form.quantity', { unit: t('units.pieces') })}
          rules={[{ required: true, message: t('validation.quantityRequired') }]}
        >
          <InputNumber style={{ width: '100%' }} min={1} precision={0} />
        </Form.Item>

        <Row gutter={12}>
          <Col xs={12}>
            <Form.Item
              name="packagesExpected"
              label={t('items.form.packagesExpected')}
              tooltip={t('items.form.packagesTooltip')}
            >
              <InputNumber style={{ width: '100%' }} min={0} precision={0} />
            </Form.Item>
          </Col>
          <Col xs={12}>
            <Form.Item name="packagesReceived" label={t('items.form.packagesReceived')}>
              <InputNumber style={{ width: '100%' }} min={0} precision={0} />
            </Form.Item>
          </Col>
        </Row>

        {Number(packagesExpected ?? 0) > Number(packagesReceived ?? 0) ? (
          <Alert
            type="warning"
            showIcon
            style={{ marginBottom: 12 }}
            message={t('items.packages.missing', { count: Number(packagesExpected) - Number(packagesReceived ?? 0) })}
          />
        ) : null}

        <Form.Item
          name="chinaShippingCny"
          label={t('items.form.chinaShipping')}
          tooltip={t('items.form.chinaShippingTooltip')}
          rules={[{ required: true, message: t('validation.chinaShippingRequired') }]}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={1} precision={4} />
        </Form.Item>

        <Form.Item
          name="weightKgPerUnit"
          label={t('items.form.weight', { unit: kg })}
          tooltip={t('items.form.weightTooltip')}
          rules={[{ required: true, message: t('validation.weightRequired') }]}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={0.01} precision={6} />
        </Form.Item>

        <Form.Item
          name="unitVolumeCbm"
          label={t('items.form.unitVolume', { unit: m3 })}
          tooltip={t('items.form.unitVolumeTooltip')}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={0.0001} precision={6} />
        </Form.Item>

        {netVolume > 0 ? (
          <div className="hint-block" style={{ marginBottom: 12 }}>
            {t('items.form.volumePreview', { value: volumeValue(netVolume, ''), unit: m3 })}
          </div>
        ) : null}

        <Form.Item name="boxId" label={t('items.form.box')}>
          <Select
            allowClear
            placeholder={t('items.form.boxPlaceholder')}
            options={boxes.map((box) => ({
              value: box.id,
              label: t('items.form.boxOption', {
                number: box.boxNumber,
                weight: weightValue(box.grossWeightKg, kg),
                billing: t(billingLabelKey(box.billingType)),
              }),
            }))}
          />
        </Form.Item>

        {selectedBox && selectedBox.volumeCbm && !netVolume ? (
          <Alert
            type="warning"
            showIcon
            style={{ marginBottom: 12 }}
            message={t('validation.volumeOrDimensions')}
          />
        ) : null}

        <Form.Item name="chinaTrackingNo" label={t('items.form.tracking')}>
          <Input placeholder={t('items.form.trackingPlaceholder')} maxLength={80} />
        </Form.Item>

        <Form.Item name="comment" label={t('common.comment')}>
          <Input.TextArea rows={2} maxLength={500} />
        </Form.Item>

        {preview !== null ? (
          <Alert
            type="info"
            showIcon
            message={t('items.form.previewTitle', { value: moneyValue(preview, batch.localCurrency) })}
            description={t('items.form.previewText')}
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

function numberOrNull(value: number | string | null | undefined): number | null {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  const num = Number(value);
  return Number.isFinite(num) ? num : null;
}

/** Места — целые штуки: дробные значения просто отбрасываем. */
function intOrNull(value: number | string | null | undefined): number | null {
  const num = numberOrNull(value);
  return num === null ? null : Math.max(0, Math.round(num));
}
