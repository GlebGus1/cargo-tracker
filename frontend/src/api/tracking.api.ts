import { api } from './client';
import type { PublicTracking } from './types';

/**
 * Публичное отслеживание партии по токену (`GET /public/track/{token}`).
 *
 * Эндпоинт открыт без авторизации, но через общий экземпляр axios: если у
 * клиента есть активная сессия, токен просто подставится — ответ от этого
 * не меняется (бэкенд отдаёт один и тот же «безопасный» набор полей).
 */
export const trackingApi = {
  track(token: string): Promise<PublicTracking> {
    return api.get<PublicTracking>(`/public/track/${encodeURIComponent(token)}`).then((r) => r.data);
  },
};

/** Публичная ссылка для клиента: её копируем из карточки партии. */
export function publicTrackingUrl(token: string): string {
  return `${window.location.origin}/track/${token}`;
}
