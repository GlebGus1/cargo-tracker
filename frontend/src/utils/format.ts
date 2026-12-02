import i18n, { intlLocale } from '../i18n';

/**
 * Форматирование чисел и весов под текущий язык: у ru/zh/en разные
 * разделители разрядов и десятичного знака.
 */
function numberFormatter(min: number, max: number): Intl.NumberFormat {
  return new Intl.NumberFormat(intlLocale(), { minimumFractionDigits: min, maximumFractionDigits: max });
}

/** Единицу измерения можно передать пустой строкой — тогда она не дублируется. */
function withUnit(formatted: string, unit: string): string {
  return unit ? `${formatted} ${unit}` : formatted;
}

export function moneyValue(value: number | string | null | undefined, currency?: string): string {
  if (value === null || value === undefined || value === '') return '—';
  const num = Number(value);
  if (!Number.isFinite(num)) return '—';
  const formatted = numberFormatter(2, 2).format(num);
  return currency ? `${formatted} ${currency}` : formatted;
}

export function moneyParts(value: number | string | null | undefined, currency?: string) {
  const str = moneyValue(value, currency);
  const match = str.match(/^([\d\s\u00a0.,]+)\s*(.*)$/);
  if (!match) return { value: str, currency: '' };
  return { value: match[1].trim(), currency: match[2] ?? '' };
}

export function amountValue(value: number | string | null | undefined, digits = 2): string {
  if (value === null || value === undefined || value === '') return '—';
  const num = Number(value);
  if (!Number.isFinite(num)) return '—';
  return numberFormatter(digits, digits).format(num);
}

export function rateValue(value: number | string | null | undefined, digits = 4): string {
  if (value === null || value === undefined) return '—';
  const num = Number(value);
  if (!Number.isFinite(num)) return '—';
  return numberFormatter(0, digits).format(num);
}

export function weightValue(value: number | string | null | undefined, unit = 'кг'): string {
  if (value === null || value === undefined) return '—';
  const num = Number(value);
  if (!Number.isFinite(num)) return '—';
  return withUnit(numberFormatter(0, 3).format(num), unit);
}

/** Объём в м³: до 6 знаков — слишком мелкие доли у одной штуки. */
export function volumeValue(value: number | string | null | undefined, unit = 'м³'): string {
  if (value === null || value === undefined) return '—';
  const num = Number(value);
  if (!Number.isFinite(num)) return '—';
  return withUnit(numberFormatter(0, 6).format(num), unit);
}

/** Плотность кг/м³ — по ней видно, объёмный груз или тяжёлый. */
export function densityValue(value: number | string | null | undefined, unit = 'кг/м³'): string {
  if (value === null || value === undefined) return '—';
  const num = Number(value);
  if (!Number.isFinite(num) || num <= 0) return '—';
  return withUnit(numberFormatter(0, 2).format(num), unit);
}

export function percentValue(value: number | string | null | undefined): string {
  if (value === null || value === undefined) return '—';
  const num = Number(value);
  if (!Number.isFinite(num)) return '—';
  return `${numberFormatter(0, 2).format(num)} %`;
}

/** Дата в принятом для языка формате (ru/zh/en). */
export function formatDate(value: string | null | undefined): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  return new Intl.DateTimeFormat(intlLocale(), { day: '2-digit', month: 'short', year: 'numeric' }).format(date);
}

/**
 * Числом день.месяц.год — для бейджа тарифа («PRO (до 15.11.2025)»):
 * коротко и привычно, при этом не зависит от локали браузера.
 */
export function formatPlainDate(value: string | null | undefined): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  const day = String(date.getDate()).padStart(2, '0');
  const month = String(date.getMonth() + 1).padStart(2, '0');
  return `${day}.${month}.${date.getFullYear()}`;
}

/**
 * Короткий формат даты и времени — используется в списках («создана 12 окт. 2025, 14:03»).
 */
export function dateTime(value: string | number | null | undefined): string {
  if (value === null || value === undefined || value === '') return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  return new Intl.DateTimeFormat(intlLocale(), {
    day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit',
  }).format(date);
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  return new Intl.DateTimeFormat(intlLocale(), {
    day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit',
  }).format(date);
}

/** Язык интерфейса в данный момент (нужен для запроса выгрузки Excel). */
export function currentUiLang(): string {
  return i18n.language;
}
