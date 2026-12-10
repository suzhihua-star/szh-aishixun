import axios, { AxiosError, type AxiosInstance, type InternalAxiosRequestConfig } from 'axios'
import { apiBaseUrl } from '../utils/env'
import { hintForHttp, messageForCode } from './errorMap'

/** 后端统一响应体，见 docs/api-contract.md §2。 */
export interface ApiEnvelope<T> {
  code: number
  message: string
  data: T
  traceId: string
}

/** 业务错误：code 为 0 之外的后端错误码，traceId 用于日志比对。 */
export class ApiError extends Error {
  readonly code: number
  readonly traceId?: string

  constructor(code: number, message: string, traceId?: string) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.traceId = traceId
  }
}

export const TOKEN_STORAGE_KEY = 'njuit.industry.token'

function newTraceId(): string {
  const uuid = typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now().toString(16)}${Math.random().toString(16).slice(2, 18)}`
  return uuid.replace(/-/g, '').slice(0, 32)
}

export const http: AxiosInstance = axios.create({
  baseURL: apiBaseUrl(),
  timeout: 15_000
})

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = localStorage.getItem(TOKEN_STORAGE_KEY)
  if (token) {
    config.headers.set('Authorization', `Bearer ${token}`)
  }
  if (!config.headers.has('X-Trace-Id')) {
    config.headers.set('X-Trace-Id', newTraceId())
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data as ApiEnvelope<unknown>
    if (body && typeof body.code === 'number' && body.code !== 0) {
      if (body.code === 2001) {
        localStorage.removeItem(TOKEN_STORAGE_KEY)
      }
      // 后端 message 往往带具体窗口/范围，优先展示；映射文案只作兜底。
      throw new ApiError(body.code, body.message?.trim() || messageForCode(body.code), body.traceId)
    }
    return response
  },
  (error: AxiosError<ApiEnvelope<unknown>>) => {
    const body = error.response?.data
    const status = error.response?.status
    if (status === 401) {
      localStorage.removeItem(TOKEN_STORAGE_KEY)
    }
    // 有业务码时按业务码说明；否则按 HTTP 状态给统一文案，避免把英文异常抛给用户（T058）。
    const code = body?.code ?? status ?? -1
    const message = body?.code
      ? body.message?.trim() || messageForCode(body.code)
      : hintForHttp(status ?? -1).title
    return Promise.reject(new ApiError(code, message, body?.traceId))
  }
)

export async function get<T>(path: string, params?: Record<string, unknown>): Promise<T> {
  const response = await http.get<ApiEnvelope<T>>(path, { params })
  return response.data.data
}

export async function post<T>(path: string, body?: unknown): Promise<T> {
  const response = await http.post<ApiEnvelope<T>>(path, body)
  return response.data.data
}

export async function put<T>(path: string, body?: unknown): Promise<T> {
  const response = await http.put<ApiEnvelope<T>>(path, body)
  return response.data.data
}

export async function del<T>(path: string, params?: Record<string, unknown>): Promise<T> {
  const response = await http.delete<ApiEnvelope<T>>(path, { params })
  return response.data.data
}
