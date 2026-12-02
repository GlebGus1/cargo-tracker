import { useEffect, useState } from 'react';
import { App, AutoComplete, Form, Input, InputNumber, Modal, Select } from 'antd';
import { useTranslation } from 'react-i18next';
import { batchApi } from '../../api/batch.api';
import { errorMessage, isProRequiredError } from '../../api/client';
import type { BatchRequestPayload, BatchResponse } from '../../api/types';
import { CURRENCY_OPTIONS, STATUS_VALUES, statusLabelKey } from '../../constants/batch';
import { applyFieldErrors } from '../../utils/formErrors';

interface BatchFormModalProps {
  open: boolean;
  /** null = создание новой партии, иначе — редактирование. */
  batch: BatchResponse | null;
  onClose(): void;
  onSaved(batch: BatchResponse): void;
  /**
   * Вызывается, когда бэкенд отказал по тарифу (403 PRO_REQUIRED) — лимит партий
   * на FREE исчерпан. Страница в ответ открывает модалку с условиями PRO.
   */
  onPlanRequired?(): void;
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
  clientCode: '',
  prepaymentLocal: 0,
};

export function BatchFormModal({ open, batch, onClose, onSaved, onPlanRequired }: BatchFormModalProps) {
  const { message } = App.useApp();
  const { t } = useTranslation();
  const [form] = Form.useForm<BatchFormValues>();
  const [saving, setSaving] = useState(false);
  /** Локальная валюта нужна только подписью у поля предоплаты. */
  const currency = Form.useWatch('localCurrency', form) ?? DEFAULT_VALUES.localCurrency;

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
            clientCode: batch.clientCode ?? '',
            prepaymentLocal: batch.prepaymentLocal ?? 0,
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
        clientCode: values.clientCode?.trim() || null,
        prepaymentLocal: Number(values.prepaymentLocal ?? 0),
      };
      const saved = batch ? await batchApi.update(batch.id, payload) : await batchApi.create(payload);
      message.success(t(batch ? 'batches.messages.updated' : 'batches.messages.created'));
      onSaved(saved);
      onClose();
    } catch (error) {
      applyFieldErrors(form, error);
      message.error(errorMessage(error, t('batches.messages.saveError')));
      if (isProRequiredError(error)) {
        // Отказ по тарифу: сообщения с кодом достаточно, но пользователю полезнее
        // сразу показать, что даёт PRO и у кого его просить.
        onPlanRequired?.();
      }
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      title={
        batch
          ? t('batch.form.titleEdit', { name: batch.name })
          : t('batch.form.titleNew')
      }
      onCancel={onClose}
      onOk={() => form.submit()}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      confirmLoading={saving}
      width={560}
    >
      <Form<BatchFormValues> form={form} layout="vertical" initialValues={DEFAULT_VALUES} onFinish={onFinish}>
        <Form.Item
          name="name"
          label={t('batch.form.name')}
          rules={[{ required: true, message: t('validation.batchNameRequired') }]}
        >
          <Input placeholder={t('batch.form.namePlaceholder')} maxLength={150} />
        </Form.Item>

        <Form.Item name="status" label={t('batch.form.status')} rules={[{ required: true }]}>
          <Select
            options={STATUS_VALUES.map((value) => ({ value, label: t(statusLabelKey(value)) }))}
          />
        </Form.Item>

        <Form.Item name="clientCode" label={t('batch.form.clientCode')} tooltip={t('batch.form.clientCodeTooltip')}>
          <Input placeholder={t('batch.form.clientCodePlaceholder')} maxLength={60} />
        </Form.Item>

        <Form.Item
          name="localCurrency"
          label={t('batch.form.currency')}
          tooltip={t('batch.form.currencyTooltip')}
          rules={[{ required: true, message: t('validation.currencyRequired') }]}
        >
          <AutoComplete options={CURRENCY_OPTIONS} placeholder="RUB" />
        </Form.Item>

        <Form.Item
          name="rateCnyToLocal"
          label={t('batch.form.rateCny')}
          rules={[{ required: true, message: t('validation.rateCnyRequired') }]}
        >
          <InputNumber style={{ width: '100%' }} min={0.000001} step={0.01} precision={6} />
        </Form.Item>

        <Form.Item
          name="rateUsdToLocal"
          label={t('batch.form.rateUsd')}
          tooltip={t('batch.form.rateUsdTooltip')}
          rules={[{ required: true, message: t('validation.rateUsdRequired') }]}
        >
          <InputNumber style={{ width: '100%' }} min={0.000001} step={0.01} precision={6} />
        </Form.Item>

        <Form.Item
          name="commissionPercent"
          label={t('batch.form.commission')}
          tooltip={t('batch.form.commissionTooltip')}
          rules={[{ required: true, message: t('validation.commissionRequired') }]}
        >
          <InputNumber style={{ width: '100%' }} min={0} max={100} step={0.5} precision={4} />
        </Form.Item>

        <Form.Item
          name="prepaymentLocal"
          label={t('batch.form.prepayment', { currency })}
          tooltip={t('batch.form.prepaymentTooltip')}
        >
          <InputNumber style={{ width: '100%' }} min={0} step={100} precision={2} />
        </Form.Item>
        <div className="hint-block" style={{ marginBottom: 12 }}>
          <span>{t('batch.form.balanceHint')}</span>
        </div>

        <Form.Item name="comment" label={t('common.comment')}>
          <Input.TextArea rows={2} maxLength={500} placeholder={t('batch.form.commentPlaceholder')} />
        </Form.Item>
      </Form>
    </Modal>
  );
}
