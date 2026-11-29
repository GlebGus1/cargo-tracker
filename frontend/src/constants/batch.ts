import type { BatchStatus } from '../api/types';

export const STATUS_LABEL: Record<BatchStatus, string> = {
  DRAFT: 'Черновик',
  PURCHASING: 'Выкуп товара',
  IN_TRANSIT: 'В пути (карго)',
  RECEIVED: 'Принято на склад',
  CLOSED: 'Закрыта',
  CANCELLED: 'Отменена',
};

export const STATUS_COLOR: Record<BatchStatus, string> = {
  DRAFT: 'default',
  PURCHASING: 'processing',
  IN_TRANSIT: 'warning',
  RECEIVED: 'success',
  CLOSED: 'purple',
  CANCELLED: 'error',
};

export const STATUS_OPTIONS: { value: BatchStatus; label: string }[] = (
  Object.keys(STATUS_LABEL) as BatchStatus[]
).map((value) => ({ value, label: STATUS_LABEL[value] }));

/** Закрытую и отменённую партию бэкенд не даёт менять — зеркалим правило на фронте. */
export const READ_ONLY_STATUSES: BatchStatus[] = ['CLOSED', 'CANCELLED'];

export const CURRENCY_OPTIONS = ['RUB', 'KZT', 'UAH', 'USD', 'EUR', 'CNY'].map((value) => ({
  value,
  label: value,
}));
