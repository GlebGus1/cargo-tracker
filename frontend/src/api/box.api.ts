import { api } from './client';
import type { CargoBoxRequestPayload, CargoBoxResponse } from './types';

export const boxApi = {
  list(batchId: number): Promise<CargoBoxResponse[]> {
    return api.get<CargoBoxResponse[]>(`/batches/${batchId}/boxes`).then((r) => r.data);
  },

  create(batchId: number, payload: CargoBoxRequestPayload): Promise<CargoBoxResponse> {
    return api.post<CargoBoxResponse>(`/batches/${batchId}/boxes`, payload).then((r) => r.data);
  },

  update(boxId: number, payload: CargoBoxRequestPayload): Promise<CargoBoxResponse> {
    return api.put<CargoBoxResponse>(`/boxes/${boxId}`, payload).then((r) => r.data);
  },

  remove(boxId: number): Promise<void> {
    return api.delete(`/boxes/${boxId}`).then(() => undefined);
  },
};
