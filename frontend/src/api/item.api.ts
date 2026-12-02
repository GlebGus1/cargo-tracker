import { api } from './client';
import type { BatchItemRequestPayload, BatchItemResponse } from './types';

export const itemApi = {
  list(batchId: number): Promise<BatchItemResponse[]> {
    return api.get<BatchItemResponse[]>(`/batches/${batchId}/items`).then((r) => r.data);
  },

  create(batchId: number, payload: BatchItemRequestPayload): Promise<BatchItemResponse> {
    return api.post<BatchItemResponse>(`/batches/${batchId}/items`, payload).then((r) => r.data);
  },

  update(itemId: number, payload: BatchItemRequestPayload): Promise<BatchItemResponse> {
    return api.put<BatchItemResponse>(`/items/${itemId}`, payload).then((r) => r.data);
  },

  remove(itemId: number): Promise<void> {
    return api.delete(`/items/${itemId}`).then(() => undefined);
  },

  /**
   * Загрузка фотофиксации позиции (фото товара, накладной, весов).
   * Ant Design Upload отдаёт File — собираем их в multipart поле «files».
   * Бэкенд сам сжимает ширину до 800 px и отдаёт обновлённую позицию.
   */
  uploadPhotos(itemId: number, files: File[]): Promise<BatchItemResponse> {
    const form = new FormData();
    files.forEach((file) => form.append('files', file));
    return api
      .post<BatchItemResponse>(`/items/${itemId}/photos`, form, { timeout: 60000 })
      .then((r) => r.data);
  },

  /** Удаление одного фото (по url) или всех фото позиции, если url не передан. */
  deletePhoto(itemId: number, url?: string): Promise<BatchItemResponse> {
    return api
      .delete<BatchItemResponse>(`/items/${itemId}/photos`, { params: url ? { url } : undefined })
      .then((r) => r.data);
  },
};
