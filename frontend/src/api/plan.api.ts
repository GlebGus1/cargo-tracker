import { api } from './client';
import type { PlanInfoDto } from './types';

/** Правила тарифа: лимиты и контакт администратора приходят с бэкенда. */
export const planApi = {
  info(): Promise<PlanInfoDto> {
    return api.get<PlanInfoDto>('/plan/info').then((r) => r.data);
  },
};
