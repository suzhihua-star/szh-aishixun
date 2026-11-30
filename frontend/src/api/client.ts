import axios, { AxiosError, type AxiosInstance, type InternalAxiosRequestConfig } from 'axios'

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

const baseURL = import.meta.env.VITE_API_BASE_URL
if (!baseURL) {
  // 缺省即错：宁可启动失败，也不要带着错误的地址发请求（T009 完成判据）。
  throw new Error('VITE_API_BASE_URL 未配置：前端无法定位后端网关（开发期见 .env.development）。')
}

export const TOKEN_STORAGE_KEY = 'njuit.industry.token'

function newTraceId(): string {
  const uuid = typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now().toString(16)}${Math.random().toString(16).slice(2, 18)}`
  return uuid.replace(/-/g, '').slice(0, 32)
}

export const http: AxiosInstance = axios.create({
  baseURL,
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
      throw new ApiError(body.code, body.message || '请求失败', body.traceId)
    }
    return response
  },
  (error: AxiosError<ApiEnvelope<unknown>>) => {
    const body = error.response?.data
    if (error.response?.status === 401) {
      localStorage.removeItem(TOKEN_STORAGE_KEY)
    }
    return Promise.reject(
      new ApiError(body?.code ?? -1, body?.message ?? error.message, body?.traceId)
    )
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
