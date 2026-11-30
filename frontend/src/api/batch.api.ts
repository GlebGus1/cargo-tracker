import { api } from './client';
import type { BatchRequestPayload, BatchResponse } from './types';

export const batchApi = {
  list(): Promise<BatchResponse[]> {
    return api.get<BatchResponse[]>('/batches').then((r) => r.data);
  },

  get(batchId: number): Promise<BatchResponse> {
    return api.get<BatchResponse>(`/batches/${batchId}`).then((r) => r.data);
  },

  create(payload: BatchRequestPayload): Promise<BatchResponse> {
    return api.post<BatchResponse>('/batches', payload).then((r) => r.data);
  },

  update(batchId: number, payload: BatchRequestPayload): Promise<BatchResponse> {
    return api.put<BatchResponse>(`/batches/${batchId}`, payload).then((r) => r.data);
  },

  remove(batchId: number): Promise<void> {
    return api.delete(`/batches/${batchId}`).then(() => undefined);
  },
};

/**
 * Скачивание xlsx: ответ приходит бинарным, поэтому сохраняем Blob сами.
 * `lang` — код языка интерфейса: бэкенд делает подписи колонок на том же языке.
 */
export async function downloadBatchExcel(batchId: number, fallbackName: string, lang: string): Promise<void> {
  const response = await api.get<Blob>(`/batches/${batchId}/export`, {
    responseType: 'blob',
    params: { lang },
  });
  const fileName = parseFileName(response.headers['content-disposition']) ?? `${fallbackName}.xlsx`;

  const url = URL.createObjectURL(response.data);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

/**
 * Имя файла из заголовка Content-Disposition: сначала пробуем filename*=UTF-8''...
 * (там кириллица и иероглифы корректно закодированы), затем обычный filename=.
 */
function parseFileName(disposition: unknown): string | null {
  const header = String(disposition ?? '');
  const extended = /filename\*=(?:UTF-8|utf-8)''([^;]+)/i.exec(header);
  if (extended?.[1]) {
    try {
      return decodeURIComponent(extended[1].trim().replace(/"/g, ''));
    } catch {
      /* некорректный percent-encoding — переходим к обычному filename */
    }
  }
  const plain = /filename="?([^";]+)"?/i.exec(header);
  return plain?.[1]?.trim() ?? null;
}
