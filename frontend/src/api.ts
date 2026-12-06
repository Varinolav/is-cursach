// Клиент REST API. Вход — по логину и паролю (HTTP Basic); данные входа хранятся до закрытия вкладки.

export interface User {
  id: number;
  login: string;
  full_name: string;
  role: 'admin' | 'dispatcher' | 'station_operator' | 'depot_operator' | 'driver';
  station_id: number | null;
  depot_id: number | null;
}

export class ApiError extends Error {
  reasons: string[];
  constructor(message: string, reasons: string[] = []) {
    super(message);
    this.reasons = reasons;
  }
}

const KEY = 'fuel-auth';

export function saveCredentials(login: string, password: string) {
  sessionStorage.setItem(KEY, btoa(unescape(encodeURIComponent(login + ':' + password))));
}

export function clearCredentials() {
  sessionStorage.removeItem(KEY);
}

export function hasCredentials() {
  return sessionStorage.getItem(KEY) !== null;
}

// eslint-disable-next-line @typescript-eslint/no-explicit-any
export async function api<T = any>(method: string, path: string, body?: unknown): Promise<T> {
  const res = await fetch('/api' + path, {
    method,
    headers: {
      Authorization: 'Basic ' + (sessionStorage.getItem(KEY) ?? ''),
      'Content-Type': 'application/json',
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (res.status === 401) {
    throw new ApiError('Неверный логин или пароль');
  }
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) {
    throw new ApiError(data?.message ?? 'Ошибка ' + res.status, data?.reasons ?? []);
  }
  return data as T;
}

export const get = <T = any>(path: string) => api<T>('GET', path); // eslint-disable-line @typescript-eslint/no-explicit-any
export const post = <T = any>(path: string, body?: unknown) => api<T>('POST', path, body ?? {}); // eslint-disable-line @typescript-eslint/no-explicit-any
export const put = <T = any>(path: string, body?: unknown) => api<T>('PUT', path, body); // eslint-disable-line @typescript-eslint/no-explicit-any
export const del = (path: string) => api('DELETE', path);
