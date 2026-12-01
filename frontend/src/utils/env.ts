/**
 * 运行时环境变量读取（T045）。
 *
 * 缺配置时立刻抛错，避免请求打到错误地址后才出现难以定位的 404。
 */
export function requireEnv(name: string): string {
  const value = import.meta.env[name] as string | undefined
  if (!value || value.trim().length === 0) {
    throw new Error(`${name} 未配置：前端无法定位后端网关（开发期见 .env.development）。`)
  }
  return value.trim()
}

export function apiBaseUrl(): string {
  return requireEnv('VITE_API_BASE_URL')
}
