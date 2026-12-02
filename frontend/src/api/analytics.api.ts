import { api } from './client';
import type { AnalyticsSummary } from './types';

/**
 * Сводка аналитики по всем партиям текущего пользователя.
 * Все суммы считает бэкенд (через SQL-агрегаты), фронт только показывает.
 */
export const analyticsApi = {
  summary(): Promise<AnalyticsSummary> {
    return api.get<AnalyticsSummary>('/analytics/summary').then((r) => r.data);
  },
};
