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
};
