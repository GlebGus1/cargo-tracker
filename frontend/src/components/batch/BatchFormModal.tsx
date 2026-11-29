import { useEffect, useState } from 'react';
import { App, AutoComplete, Form, Input, InputNumber, Modal, Select } from 'antd';
import { batchApi } from '../../api/batch.api';
import { errorMessage } from '../../api/client';
import type { BatchRequestPayload, BatchResponse } from '../../api/types';
import { CURRENCY_OPTIONS, STATUS_OPTIONS } from '../../constants/batch';
import { applyFieldErrors } from '../../utils/formErrors';

interface BatchFormModalProps {
  open: boolean;
  /** null = создание новой партии, иначе — редактирование. */
  batch: BatchResponse | null;
  onClose(): void;
  onSaved(batch: BatchResponse): void;
}

type BatchFormValues = BatchRequestPayload;

const DEFAULT_VALUES: BatchFormValues = {
  name: '',
  status: 'DRAFT',
  localCurrency: 'RUB',
  rateCnyToLocal: 12.4,
  rateUsdToLocal: 108,
  commissionPercent: 5,
  comment: '',
};

export function BatchFormModal({ open, batch, onClose, onSaved }: BatchFormModalProps) {
  const { message } = App.useApp();
  const [form] = Form.useForm<BatchFormValues>();
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!open) {
      return;
    }
    form.setFieldsValue(
      batch
        ? {
            name: batch.name,
            status: batch.status,
            localCurrency: batch.localCurrency,
            rateCnyToLocal: batch.rateCnyToLocal,
            rateUsdToLocal: batch.rateUsdToLocal,
            commissionPercent: batch.commissionPercent,
            comment: batch.comment ?? '',
          }
        : DEFAULT_VALUES,
    );
  }, [open, batch, form]);

  const onFinish = async (values: BatchFormValues) => {
    setSaving(true);
    try {
      const payload: BatchRequestPayload = {
        name: values.name.trim(),
        status: values.status,
        localCurrency: (values.localCurrency ?? 'RUB').toUpperCase(),
        rateCnyToLocal: Number(values.rateCnyToLocal),
        rateUsdToLocal: Number(values.rateUsdToLocal),
        commissionPercent: Number(values.commissionPercent ?? 0),
        comment: values.comment?.trim() || null,
      };
      const saved = batch ? await batchApi.update(batch.id, payload) : await batchApi.create(payload);
      message.success(batch ? 'Партия обновлена, себестоимость пересчитана' : 'Партия создана');
      onSaved(saved);
      onClose();
    } catch (error) {
      applyFieldErrors(form, error);
      message.error(errorMessage(error, 'Не удалось сохранить партию'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      title={batch ? `Партия «${batch.name}»` : 'Новая партия закупки'}
      onCancel={onClose}
      onOk={() => form.submit()}
      okText="Сохранить"
      cancelText="Отмена"
      confirmLoading={saving}
      width={560}
    >
      <Form<BatchFormValues> form={form} layout="vertical" initialValues={DEFAULT_VALUES} onFinish={onFinish}>
        <Form.Item name="name" label="Название партии" rules={[{ required: true, message: 'Укажите название' }]}>
          <Input placeholder="Партия №12 · чехлы и стёкла, 1688" maxLength={150} />
        </Form.Item>

        <Form.Item name="status" label="Статус" rules={[{ required: true }]}>
          <Select options={STATUS_OPTIONS} />
        </Form.Item>

        <Form.Item
          name="localCurrency"
          label="Локальная валюта себестоимости"
          tooltip="В ней отображаются все расчёты: RUB, KZT, UAH..."
          rules={[{ required: true, message: 'Укажите валюту' }]}
        >
          <AutoComplete options={CURRENCY_OPTIONS} placeholder="RUB" />
        </Form.Item>

        <Form.Item
          name="rateCnyToLocal"
          label="Курс 1 CNY → локальная валюта"
          rules={[{ required: true, message: 'Укажите курс юаня' }]}
        >
          <InputNumber style={{ width: '100%' }} min={0.000001} step={0.01} precision={6} />
        </Form.Item>

        <Form.Item
          name="rateUsdToLocal"
          label="Курс 1 USD → локальная валюта"
          tooltip="По этому курсу пересчитывается карго-доставка (тарифы в $)"
          rules={[{ required: true, message: 'Укажите курс доллара' }]}
        >
          <InputNumber style={{ width: '100%' }} min={0.000001} step={0.01} precision={6} />
        </Form.Item>

        <Form.Item
          name="commissionPercent"
          label="Комиссия байера, %"
          tooltip="Начисляется на стоимость товара + доставка по Китаю"
          rules={[{ required: true, message: 'Укажите комиссию' }]}
        >
          <InputNumber style={{ width: '100%' }} min={0} max={100} step={0.5} precision={4} />
        </Form.Item>

        <Form.Item name="comment" label="Комментарий">
          <Input.TextArea rows={2} maxLength={500} placeholder="Оплата картой продавца, отгрузка 15.10..." />
        </Form.Item>
      </Form>
    </Modal>
  );
}
