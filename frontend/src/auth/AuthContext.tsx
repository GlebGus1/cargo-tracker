import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import i18n from '../i18n';
import { authApi } from '../api/auth.api';
import { errorCode, errorMessage, ERROR_CODE } from '../api/client';
import { tokenStore } from '../api/tokenStore';
import type { AuthResponse, UserDto } from '../api/types';

interface AuthContextValue {
  user: UserDto | null;
  /** true, пока проверяем сохранённую сессию при первой загрузке страницы. */
  checking: boolean;
  login(usernameOrEmail: string, password: string): Promise<void>;
  register(username: string, email: string, password: string): Promise<void>;
  logout(): void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserDto | null>(null);
  const [checking, setChecking] = useState<boolean>(Boolean(tokenStore.accessToken()));

  // Проверяем сохранённый access-токен: если он просрочен, интерцептор axios
  // сам обновит пару токенов или отправит пользователя на /login.
  useEffect(() => {
    if (!tokenStore.accessToken()) {
      return;
    }
    authApi
      .me()
      .then((profile) => {
        tokenStore.updateProfile(profile);
        setUser(profile);
      })
      .catch(() => tokenStore.clear())
      .finally(() => setChecking(false));
  }, []);

  const applySession = useCallback((session: AuthResponse) => {
    tokenStore.save(session);
    setUser(session.user);
  }, []);

  const login = useCallback(
    async (usernameOrEmail: string, password: string) => {
      try {
        applySession(await authApi.login({ usernameOrEmail, password }));
      } catch (error) {
        if (errorCode(error) === ERROR_CODE.accountBlocked) {
          // Сообщение бэкенда переведено только на русский, а объяснять исход
          // (заблокировал администратор) надо понятно и на языке интерфейса.
          throw new Error(i18n.t('auth.login.blockedText'));
        }
        throw new Error(errorMessage(error, i18n.t('auth.login.errorFallback')));
      }
    },
    [applySession],
  );

  const register = useCallback(
    async (username: string, email: string, password: string) => {
      try {
        applySession(await authApi.register({ username, email, password }));
      } catch (error) {
        throw new Error(errorMessage(error, i18n.t('auth.register.errorFallback')));
      }
    },
    [applySession],
  );

  const logout = useCallback(() => {
    tokenStore.clear();
    setUser(null);
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({ user, checking, login, register, logout }),
    [user, checking, login, register, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth должен вызываться внутри <AuthProvider>');
  }
  return context;
}
