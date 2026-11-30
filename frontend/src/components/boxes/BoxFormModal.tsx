import { useEffect, useMemo, useState } from 'react';
import { Alert, App, Form, Input, InputNumber, Modal, Select, Space, Tag } from 'antd';
import { useTranslation } from 'react-i18next';
import { boxApi } from '../../api/box.api';
import { errorMessage } from '../../api/client';
import type { BatchResponse, BillingType, CargoBoxRequestPayload, CargoBoxResponse } from '../../api/types';
import { BILLING_VALUES, BULKY_DENSITY_THRESHOLD, billingLabelKey } from '../../constants/batch';
import { densityValue, moneyValue, volumeValue } from '../../utils/format';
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
  tariffUsd: number;
  billingType: BillingType;
  packingUsd: number;
  insuranceUsd: number;
  lengthCm?: number | null;
  widthCm?: number | null;
  heightCm?: number | null;
  volumeCbm?: number | null;
}

const DEFAULT_VALUES: BoxFormValues = {
  boxNumber: '',
  grossWeightKg: 0,
  tariffUsd: 4,
  billingType: 'BY_WEIGHT',
  packingUsd: 0,
  insuranceUsd: 0,
  lengthCm: null,
  widthCm: null,
  heightCm: null,
  volumeCbm: null,
};

/**
 * Коробка карго: габариты → объём → плотность, тип тарификации и стоимость доставки.
 * Математика здесь только для предпросмотра; сервер считает так же (BigDecimal, HALF_UP).
 */
export function BoxFormModal({ open, box, batch, onClose, onSaved }: BoxFormModalProps) {
  const { message } = App.useApp();
  const { t } = useTranslation();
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
            tariffUsd: box.tariffUsd ?? box.tariffPerKgUsd,
            billingType: box.billingType ?? 'BY_WEIGHT',
            packingUsd: box.packingUsd,
            insuranceUsd: box.insuranceUsd,
            lengthCm: box.lengthCm,
            widthCm: box.widthCm,
            heightCm: box.heightCm,
            volumeCbm: box.volumeCbm || null,
          }
        : { ...DEFAULT_VALUES, boxNumber: `BOX-${String((batch.boxesCount ?? 0) + 1).padStart(3, '0')}` },
    );
  }, [open, box, batch.boxesCount, form]);

  const gross = Form.useWatch('grossWeightKg', form);
  const tariff = Form.useWatch('tariffUsd', form);
  const billing = Form.useWatch('billingType', form) ?? 'BY_WEIGHT';
  const packing = Form.useWatch('packingUsd', form);
  const insurance = Form.useWatch('insuranceUsd', form);
  const lengthCm = Form.useWatch('lengthCm', form);
  const widthCm = Form.useWatch('widthCm', form);
  const heightCm = Form.useWatch('heightCm', form);
  const volumeManual = Form.useWatch('volumeCbm', form);

  const preview = useMemo(
    () => estimateBox({ lengthCm, widthCm, heightCm, volumeCbm: volumeManual, gross, tariff, packing, insurance, billing }),
    [lengthCm, widthCm, heightCm, volumeManual, gross, tariff, packing, insurance, billing],
  );
  const previewLocal = preview.usd * Number(batch.rateUsdToLocal ?? 0);
  const bulky = preview.volume > 0 && preview.density > 0 && preview.density < BULKY_DENSITY_THRESHOLD;

  const onFinish = async (values: BoxFormValues) => {
    setSaving(true);
    try {
      const payload: CargoBoxRequestPayload = {
        boxNumber: values.boxNumber.trim(),
        grossWeightKg: Number(values.grossWeightKg ?? 0),
        tariffUsd: Number(values.tariffUsd ?? 0),
        billingType: values.billingType ?? 'BY_WEIGHT',
        packingUsd: Number(values.packingUsd ?? 0),
        insuranceUsd: Number(values.insuranceUsd ?? 0),
        lengthCm: numberOrNull(values.lengthCm),
        widthCm: numberOrNull(values.widthCm),
        heightCm: numberOrNull(values.heightCm),
        volumeCbm: numberOrNull(values.volumeCbm),
      };
      if (box) {
        await boxApi.update(box.id, payload);
      } else {
        await boxApi.create(batch.id, payload);
      }
      message.success(t('boxes.form.saved'));
      onSaved();
      onClose();
    } catch (error) {
      applyFieldErrors(form, error);
      message.error(errorMessage(error, t('boxes.form.saveError')));
    } finally {
      setSaving(false);
    }
  };

  const kg = t('units.kg');
  const m3 = t('units.m3');
  const kgPerM3 = t('units.kgPerM3');

  return (
    <Modal
      open={open}
      title={box ? t('boxes.form.titleEdit', { number: box.boxNumber }) : t('boxes.form.titleNew')}
      onCancel={onClose}
      onOk={() => form.submit()}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      confirmLoading={saving}
      width={640}
    >
      <Form<BoxFormValues> form={form} layout="vertical" initialValues={DEFAULT_VALUES} onFinish={onFinish}>
        <Form.Item
          name="boxNumber"
          label={t('boxes.form.number')}
          rules={[{ required: true, message: t('validation.boxNumberRequired') }]}
        >
          <Input placeholder={t('boxes.form.placeholderNumber')} maxLength={60} />
        </Form.Item>

        <Form.Item
          name="grossWeightKg"
          label={t('boxes.form.gross', { unit: kg })}
          tooltip={t('boxes.form.grossTooltip')}
          rules={[{ required: true, message: t('validation.grossWeightRequired') }]}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={0.5} precision={3} />
        </Form.Item>

        <Form.Item
          name="billingType"
          label={t('boxes.form.billing')}
          tooltip={t('boxes.form.billingTooltip')}
          rules={[{ required: true }]}
        >
          <Select
            options={BILLING_VALUES.map((value) => ({ value, label: t(billingLabelKey(value)) }))}
          />
        </Form.Item>

        <Form.Item
          name="tariffUsd"
          label={t(billing === 'BY_VOLUME' ? 'boxes.form.tariffVolume' : 'boxes.form.tariffWeight')}
          rules={[{ required: true, message: t('validation.tariffRequired') }]}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={0.1} precision={4} />
        </Form.Item>

        <Form.Item name="packingUsd" label={t('boxes.form.packing')} rules={[{ required: true, message: t('validation.packingRequired') }]}>
          <InputNumber style={{ width: '100%' }} min={0} step={1} precision={4} />
        </Form.Item>

        <Form.Item name="insuranceUsd" label={t('boxes.form.insurance')} rules={[{ required: true, message: t('validation.insuranceRequired') }]}>
          <InputNumber style={{ width: '100%' }} min={0} step={1} precision={4} />
        </Form.Item>

        <Form.Item label={t('boxes.form.dimensions', { optional: t('common.optional') })}>
          <Space.Compact block>
            <Form.Item name="lengthCm" noStyle>
              <InputNumber style={{ width: '33%' }} min={0} placeholder={t('boxes.form.length')} precision={2} />
            </Form.Item>
            <Form.Item name="widthCm" noStyle>
              <InputNumber style={{ width: '33%' }} min={0} placeholder={t('boxes.form.width')} precision={2} />
            </Form.Item>
            <Form.Item name="heightCm" noStyle>
              <InputNumber style={{ width: '34%' }} min={0} placeholder={t('boxes.form.height')} precision={2} />
            </Form.Item>
          </Space.Compact>
        </Form.Item>

        <Form.Item
          name="volumeCbm"
          label={t('boxes.form.volumeManual', { unit: m3 })}
          tooltip={t('boxes.form.volumeManualTooltip')}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={0.0001} precision={6} />
        </Form.Item>

        <div className="hint-block" style={{ marginBottom: 12 }}>
          <span>
            {t('boxes.form.volumePreview', {
              volume: volumeValue(preview.volume, ''),
              unitVolume: m3,
              density: densityValue(preview.density, ''),
              unitDensity: kgPerM3,
            })}
          </span>
          {bulky ? (
            <Tag color="volcano">
              {t('density.bulky', { density: densityValue(preview.density, ''), unit: kgPerM3 })}
            </Tag>
          ) : preview.density > 0 ? (
            <Tag color="green">
              {t('density.heavy', { density: densityValue(preview.density, ''), unit: kgPerM3 })}
            </Tag>
          ) : (
            <Tag>{t('density.unknown')}</Tag>
          )}
        </div>

        <Alert
          type="info"
          showIcon
          message={t(
            billing === 'BY_VOLUME' ? 'boxes.form.costPreviewByVolume' : 'boxes.form.costPreviewByWeight',
            { usd: moneyValue(preview.usd), local: moneyValue(previewLocal, batch.localCurrency) },
          )}
          description={t(billing === 'BY_VOLUME' ? 'boxes.form.formulaByVolume' : 'boxes.form.formulaByWeight')}
        />
      </Form>
    </Modal>
  );
}

interface EstimateInput {
  lengthCm?: number | null;
  widthCm?: number | null;
  heightCm?: number | null;
  volumeCbm?: number | null;
  gross?: number | null;
  tariff?: number | null;
  packing?: number | null;
  insurance?: number | null;
  billing: BillingType;
}

/**
 * Предпросмотр так же, как считает бэкенд:
 * объём = Д×Ш×В / 1 000 000 (если заданы все три стороны), иначе — ручной ввод.
 * База тарифа: объём для BY_VOLUME, вес брутто для BY_WEIGHT.
 */
function estimateBox(input: EstimateInput) {
  const l = Number(input.lengthCm ?? 0);
  const w = Number(input.widthCm ?? 0);
  const h = Number(input.heightCm ?? 0);
  const fromDims = l > 0 && w > 0 && h > 0 ? (l * w * h) / 1_000_000 : 0;
  const volume = fromDims > 0 ? fromDims : Number(input.volumeCbm ?? 0);
  const gross = Number(input.gross ?? 0);
  const tariff = Number(input.tariff ?? 0);
  const base = input.billing === 'BY_VOLUME' ? volume : gross;
  const usd = base * tariff + Number(input.packing ?? 0) + Number(input.insurance ?? 0);

  return {
    volume,
    density: volume > 0 ? gross / volume : 0,
    usd,
    fromDimensions: fromDims > 0,
  };
}

function numberOrNull(value: number | string | null | undefined): number | null {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  const num = Number(value);
  return Number.isFinite(num) ? num : null;
}
