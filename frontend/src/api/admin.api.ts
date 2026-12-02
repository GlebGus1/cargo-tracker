import { api } from './client';
import type { AdminUserDto, GrantPlanPayload } from './types';

/**
 * API админ-панели. Роль здесь не проверяем — это делает бэкенд
 * (`/api/admin/**` доступен только ROLE_ADMIN), а интерфейс просто
 * не показывает лишнее меню обычным пользователям.
 */
export const adminApi = {
  users(): Promise<AdminUserDto[]> {
    return api.get<AdminUserDto[]>('/admin/users').then((r) => r.data);
  },

  /** Выдача PRO/PRO_TRIAL и сброс на FREE. */
  changePlan(userId: number, payload: GrantPlanPayload): Promise<AdminUserDto> {
    return api.put<AdminUserDto>(`/admin/users/${userId}/plan`, payload).then((r) => r.data);
  },

  /** Блокировка и разблокировка учётки. */
  setBlocked(userId: number, blocked: boolean): Promise<AdminUserDto> {
    return api.put<AdminUserDto>(`/admin/users/${userId}/blocked`, { blocked }).then((r) => r.data);
  },
};
