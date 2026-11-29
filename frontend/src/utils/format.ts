const money = new Intl.NumberFormat('ru-RU', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const weight = new Intl.NumberFormat('ru-RU', { minimumFractionDigits: 0, maximumFractionDigits: 3 });
const rate = new Intl.NumberFormat('ru-RU', { minimumFractionDigits: 2, maximumFractionDigits: 6 });

/** Деньги: 1234.5 -> "1 234,50" (везде локаль ru-RU, разделитель — неразрывный пробел). */
export function moneyValue(value: number | null | undefined, currency?: string): string {
  const formatted = money.format(value ?? 0);
  return currency ? `${formatted} ${currency}` : formatted;
}

export function rateValue(value: number | null | undefined): string {
  return rate.format(value ?? 0);
}

export function weightValue(value: number | null | undefined): string {
  return `${weight.format(value ?? 0)} кг`;
}

export function percentValue(value: number | null | undefined): string {
  return `${rate.format(value ?? 0)} %`;
}

export function dateTime(value: string | null | undefined): string {
  if (!value) {
    return '—';
  }
  return new Date(value).toLocaleString('ru-RU', { dateStyle: 'short', timeStyle: 'short' });
}
