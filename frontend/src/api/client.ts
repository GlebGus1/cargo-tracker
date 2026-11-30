import axios, { AxiosError, type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios';
import i18n from '../i18n';
import { tokenStore } from './tokenStore';
import type { ApiErrorResponse, AuthResponse } from './types';

export const BASE_URL: string = import.meta.env.VITE_API_URL ?? '/api';

type RetriableConfig = InternalAxiosRequestConfig & { _retried?: boolean };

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

function forceLogout(): void {
  tokenStore.clear();
  if (!window.location.pathname.startsWith('/login')) {
    window.location.assign('/login?reason=expired');
  }
}

// --- Перехватчик ответа: 401 -> пробуем обновить токен и повторить запрос ---
api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const config = error.config as RetriableConfig | undefined;
    const status = error.response?.status;
    const isAuthCall = config?.url?.includes('/auth/');

    if (status !== 401 || !config || config._retried || isAuthCall || !tokenStore.refreshToken()) {
      return Promise.reject(error);
    }

    config._retried = true;
    try {
      await refreshSession();
      return api.request(config as AxiosRequestConfig);
    } catch {
      forceLogout();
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
