import axios from 'axios';
import type { AxiosResponse, InternalAxiosRequestConfig } from 'axios';
import { useAuthStore } from '../store/authStore.ts';

export const apiBasePath = import.meta.env?.MODE === 'embedded' ? '' : '/api';
export const api = axios.create({ baseURL: apiBasePath, withCredentials: true });

api.interceptors.request.use((config) => {
  const token = useAuthStore.getState().token;
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

let refreshRequest: Promise<AxiosResponse> | null = null;

// Share one cookie-only refresh across concurrent failures and initial session recovery.
export function refreshSession(): Promise<AxiosResponse> {
  if (!refreshRequest) {
    refreshRequest = axios.post(`${apiBasePath}/auth/refresh`, {}, { withCredentials: true })
      .then((response) => {
        const header = response.headers['authorization'];
        if (typeof header !== 'string' || !header.startsWith('Bearer ')) {
          throw new Error('No access token returned');
        }
        useAuthStore.getState().setToken(header.substring(7));
        return response;
      })
      .catch((error: unknown) => {
        useAuthStore.getState().clearAuth();
        throw error;
      })
      .finally(() => { refreshRequest = null; });
  }
  return refreshRequest;
}

api.interceptors.response.use(
  (response) => {
    const header = response.headers['authorization'];
    if (typeof header === 'string' && header.startsWith('Bearer ')) {
      useAuthStore.getState().setToken(header.substring(7));
    }
    return response;
  },
  async (error: unknown) => {
    if (!axios.isAxiosError(error) || !error.config) throw error;
    const request = error.config as InternalAxiosRequestConfig & { _retry?: boolean };
    if (error.response?.status !== 401 || request._retry
        || request.url?.includes('/auth/login') || request.url?.includes('/auth/register')
        || request.url?.includes('/auth/refresh')) throw error;
    request._retry = true;
    await refreshSession();
    request.headers.Authorization = `Bearer ${useAuthStore.getState().token}`;
    return api(request);
  }
);
