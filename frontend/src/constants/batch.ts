import type { BatchStatus, BillingType } from '../api/types';

/**
 * Справочники статусов и типов тарификации.
 *
 * Подписи держат не здесь, а в словарях i18n (ключи `batch.status.*`
 * и `boxes.billing.*`) — тут только значения и цвета Ant Design.
 */
export const STATUS_VALUES: BatchStatus[] = [
  'DRAFT',
  'PURCHASING',
  'IN_TRANSIT',
  'RECEIVED',
  'CLOSED',
  'CANCELLED',
];

export const STATUS_COLOR: Record<BatchStatus, string> = {
  DRAFT: 'default',
  PURCHASING: 'processing',
  IN_TRANSIT: 'warning',
  RECEIVED: 'success',
  CLOSED: 'purple',
  CANCELLED: 'error',
};

/** Ключ перевода для статуса партии. */
export function statusLabelKey(status: BatchStatus): string {
  return `batch.status.${status}`;
}

export const BILLING_VALUES: BillingType[] = ['BY_WEIGHT', 'BY_VOLUME'];

/** Ключ перевода для типа тарификации коробки. */
export function billingLabelKey(billingType: BillingType | undefined | null): string {
  return `boxes.billing.${billingType ?? 'BY_WEIGHT'}`;
}

/** Плотность ниже этой отметки — груз объёмный (считаем его по м³). */
export const BULKY_DENSITY_THRESHOLD = 100;

/** Закрытую и отменённую партию бэкенд не даёт менять — зеркалим правило на фронте. */
export const READ_ONLY_STATUSES: BatchStatus[] = ['CLOSED', 'CANCELLED'];

export const CURRENCY_OPTIONS = ['RUB', 'KZT', 'UAH', 'USD', 'EUR', 'CNY'].map((value) => ({
  value,
  label: value,
}));
