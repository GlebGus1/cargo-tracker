import { api } from './client';
import type { AuthResponse, UserDto } from './types';

export const authApi = {
  register(payload: { username: string; email: string; password: string }): Promise<AuthResponse> {
    return api.post<AuthResponse>('/auth/register', payload).then((r) => r.data);
  },

  login(payload: { usernameOrEmail: string; password: string }): Promise<AuthResponse> {
    return api.post<AuthResponse>('/auth/login', payload).then((r) => r.data);
  },

  me(): Promise<UserDto> {
    return api.get<UserDto>('/auth/me').then((r) => r.data);
  },
};
