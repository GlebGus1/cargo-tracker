import type { AuthResponse, UserDto } from './types';

const ACCESS_KEY = 'cargo-tracker.accessToken';
const REFRESH_KEY = 'cargo-tracker.refreshToken';
const USER_KEY = 'cargo-tracker.user';

/**
 * Хранилище токенов в localStorage.
 * В реальном проекте refresh-токен лучше прятать в http-only cookie,
 * но для MVP localStorage + короткий access-токен (15 минут) — рабочий компромисс.
 */
export const tokenStore = {
  save(session: AuthResponse): void {
    localStorage.setItem(ACCESS_KEY, session.accessToken);
    localStorage.setItem(REFRESH_KEY, session.refreshToken);
    localStorage.setItem(USER_KEY, JSON.stringify(session.user));
  },

  updateProfile(user: UserDto): void {
    localStorage.setItem(USER_KEY, JSON.stringify(user));
  },

  clear(): void {
    localStorage.removeItem(ACCESS_KEY);
    localStorage.removeItem(REFRESH_KEY);
    localStorage.removeItem(USER_KEY);
  },

  accessToken(): string | null {
    return localStorage.getItem(ACCESS_KEY);
  },

  refreshToken(): string | null {
    return localStorage.getItem(REFRESH_KEY);
  },

  user(): UserDto | null {
    const raw = localStorage.getItem(USER_KEY);
    if (!raw) {
      return null;
    }
    try {
      return JSON.parse(raw) as UserDto;
    } catch {
      return null;
    }
  },
};
