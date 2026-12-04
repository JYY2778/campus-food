import axios, { type AxiosError } from 'axios';
import type { ApiErrorBody } from '@/types';
import { clearSession, getToken } from '@/lib/session';

/**
 * 后端约定：成功时 HTTP 200，body 就是业务 JSON（没有 code/data 包装）。
 * 失败时 HTTP 400/401/500，body 为 { code, message }。
 */
export class ApiError extends Error {
  readonly code: number;
  readonly status?: number;

  constructor(message: string, code = 0, status?: number) {
    super(message);
    this.name = 'ApiError';
    this.code = code;
    this.status = status;
  }
}

export const http = axios.create({
  baseURL: '/api',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
});

http.interceptors.request.use((config) => {
  const token = getToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

http.interceptors.response.use(
  (res) => res,
  (err: AxiosError<ApiErrorBody>) => {
    const status = err.response?.status;
    const body = err.response?.data;

    if (status === 401 || body?.code === 401) {
      clearSession();
      window.dispatchEvent(new CustomEvent('campus:unauthorized'));
      return Promise.reject(
        new ApiError(body?.message || '登录已过期，请重新登录', 401, status),
      );
    }

    let message = body?.message;
    if (!message) {
      if (status === 403) message = '没有权限执行该操作';
      else if (status === 404) message = '资源不存在';
      else if (status && status >= 500) message = '服务繁忙，请稍后重试';
      else if (err.code === 'ECONNABORTED') message = '请求超时，请稍后重试';
      else if (!err.response) message = '无法连接服务器，请确认网关 8080 已启动';
      else message = '请求失败，请稍后重试';
    }

    return Promise.reject(new ApiError(message, body?.code ?? status ?? 0, status));
  },
);

export function errText(error: unknown): string {
  if (error instanceof ApiError) return error.message;
  if (error instanceof Error) return error.message;
  if (typeof error === 'string') return error;
  return '操作失败，请稍后重试';
}

/** 取分页列表，容错：接口若直接返回数组也能用 */
export function listOf<T>(data: { list?: T[] } | T[] | null | undefined): T[] {
  if (!data) return [];
  if (Array.isArray(data)) return data;
  return data.list ?? [];
}
