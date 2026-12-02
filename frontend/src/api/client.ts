import axios, { AxiosError, type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios';
import i18n from '../i18n';
import { tokenStore } from './tokenStore';
import type { ApiErrorResponse, AuthResponse } from './types';

export const BASE_URL: string = import.meta.env.VITE_API_URL ?? '/api';

type RetriableConfig = InternalAxiosRequestConfig & { _retried?: boolean };

/**
 * Машинные коды ошибок, которые приходят с бэкенда в поле `code`.
 * Ветвимся по ним, а не по тексту: сообщения переводятся на три языка и могут
 * измениться, а код — контракт между backend и frontend.
 */
export const ERROR_CODE = {
  /** Не хватает тарифа PRO: лимит партий на FREE или попытка выгрузить Excel. */
  proRequired: 'PRO_REQUIRED',
  /** Учётку заблокировал администратор. */
  accountBlocked: 'ACCOUNT_BLOCKED',
} as const;

/** Машинный код ошибки из тела ответа (или undefined, если его нет). */
export function errorCode(error: unknown): string | undefined {
  if (error instanceof AxiosError) {
    const body = error.response?.data as ApiErrorResponse | undefined;
    return body?.code ?? undefined;
  }
  return undefined;
}

/** Тот ли это отказ по тарифу (фронт показывает модалку «запроси PRO»). */
export function isProRequiredError(error: unknown): boolean {
  return errorCode(error) === ERROR_CODE.proRequired;
}

/** Экземпляр, через который ходят ВСЕ запросы к API. */
export const api = axios.create({
  baseURL: BASE_URL,
  timeout: 20000,
  headers: { 'Content-Type': 'application/json' },
});

// --- Перехватчик запроса: подставляет Bearer-токен во каждый запрос ---
api.interceptors.request.use((config) => {
  const token = tokenStore.accessToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

let refreshPromise: Promise<AuthResponse> | null = null;

/** Один общий запрос на обновление: параллельные 401 не вызывают N refresh-запросов. */
function refreshSession(): Promise<AuthResponse> {
  if (!refreshPromise) {
    const refreshToken = tokenStore.refreshToken();
    refreshPromise = axios
      .post<AuthResponse>(`${BASE_URL}/auth/refresh`, { refreshToken })
      .then((response) => {
        tokenStore.save(response.data);
        return response.data;
      })
      .finally(() => {
        refreshPromise = null;
      });
  }
  return refreshPromise;
}

function forceLogout(reason = 'expired'): void {
  tokenStore.clear();
  if (!window.location.pathname.startsWith('/login')) {
    window.location.assign(`/login?reason=${reason}`);
  }
}

// --- Перехватчик ответа: 401 -> пробуем обновить токен и повторить запрос ---
api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const config = error.config as RetriableConfig | undefined;
    const status = error.response?.status;
    const isAuthCall = config?.url?.includes('/auth/');

    // Пользователя разблокировали/заблокировали прямо во время работы: гасим сессию,
    // чтобы он не продолжал ходить по приложению с ещё живым access-токеном.
    if (errorCode(error) === ERROR_CODE.accountBlocked && !isAuthCall) {
      forceLogout('blocked');
      return Promise.reject(error);
    }

    if (status !== 401 || !config || config._retried || isAuthCall || !tokenStore.refreshToken()) {
      return Promise.reject(error);
    }

    config._retried = true;
    try {
      await refreshSession();
      return api.request(config as AxiosRequestConfig);
    } catch (refreshError) {
      // Если отказ пришёлся на blocked-учётку, в объяснении пишем про блокировку.
      forceLogout(errorCode(refreshError) === ERROR_CODE.accountBlocked ? 'blocked' : 'expired');
      return Promise.reject(error);
    }
  },
);

/** Достать человекочитаемое сообщение ошибки из ответа бэкенда. */
export function errorMessage(error: unknown, fallback?: string): string {
  const t = (key: string) => i18n.t(key);
  const defaultFallback = fallback ?? t('common.requestError');
  if (error instanceof AxiosError) {
    const body = error.response?.data as ApiErrorResponse | Blob | string | undefined;
    if (body && typeof body === 'object' && 'message' in body) {
      return body.message ?? defaultFallback;
    }
    if (typeof body === 'string' && body.length > 0) {
      return body;
    }
    if (error.code === 'ECONNABORTED') {
      return t('common.serverTimeout');
    }
    if (!error.response) {
      return t('common.serverUnavailable');
    }
    return defaultFallback;
  }
  return error instanceof Error ? error.message : defaultFallback;
}

/** Ошибки валидации по полям (422) — чтобы подсветить их в форме Ant Design. */
export function fieldErrors(error: unknown): Record<string, string> {
  if (error instanceof AxiosError) {
    const body = error.response?.data as ApiErrorResponse | undefined;
    return body?.fieldErrors ?? {};
  }
  return {};
}
