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

/** Скачивание xlsx: ответ приходит бинарным, поэтому сохраняем Blob сами. */
export async function downloadBatchExcel(batchId: number, fallbackName: string): Promise<void> {
  const response = await api.get<Blob>(`/batches/${batchId}/export`, { responseType: 'blob' });
  const disposition = String(response.headers['content-disposition'] ?? '');
  const match = /filename="?([^";]+)"?/i.exec(disposition);
  const fileName = match?.[1] ?? `${fallbackName}.xlsx`;

  const url = URL.createObjectURL(response.data);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}
