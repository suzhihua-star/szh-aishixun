import { defineStore } from 'pinia'
import { ApiError, TOKEN_STORAGE_KEY, post } from '../api/client'

interface LoginResult {
  token: string
  userId: number
  username: string
  displayName: string
}

interface JwtPayload {
  sub: string
  username?: string
  roles?: string[]
  exp?: number
}

export interface CurrentUser {
  userId: number
  username: string
  displayName: string
  roles: string[]
}

/** 解析 JWT 载荷（不验签，签名由网关与服务端校验）。 */
function decodePayload(token: string): JwtPayload | null {
  const parts = token.split('.')
  if (parts.length !== 3) {
    return null
  }
  try {
    let base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/')
    // JWT 载荷通常不带 padding，atob 对长度不是 4 的倍数会直接抛错，导致刷新后误登出
    while (base64.length % 4 !== 0) {
      base64 += '='
    }
    const json = atob(base64)
    return JSON.parse(decodeURIComponent(escape(json))) as JwtPayload
  } catch {
    return null
  }
}

/** 角色 → 可见入口；UI 隐藏不是权限边界，服务端仍会二次鉴权（AC-21）。 */
export const ROLE_MENUS: Record<string, string[]> = {
  SYSTEM_ADMIN: ['dashboard', 'sources', 'imports', 'masterdata', 'reviews', 'skills', 'analysis', 'courses', 'knowledge', 'cases', 'proposals', 'audit', 'users', 'forecast', 'alerts'],
  SAFETY_ADMIN: ['dashboard', 'sources', 'imports', 'masterdata', 'reviews', 'skills', 'analysis', 'audit', 'users', 'alerts'],
  AUDITOR: ['dashboard', 'audit', 'masterdata', 'knowledge'],
  DATA_ANALYST: ['dashboard', 'analysis', 'masterdata', 'courses', 'knowledge', 'cases', 'forecast', 'sources', 'alerts'],
  MAJOR_LEAD: ['dashboard', 'masterdata', 'analysis', 'courses', 'knowledge', 'cases', 'proposals', 'forecast', 'reviews', 'skills', 'alerts'],
  TEACHER: ['dashboard', 'masterdata', 'imports', 'analysis', 'courses', 'knowledge', 'cases', 'proposals', 'forecast', 'skills', 'alerts']
}

interface AuthState {
  token: string | null
  user: CurrentUser | null
  loading: boolean
  error: string | null
}

export const useAuthStore = defineStore('auth', {
  state: (): AuthState => ({
    token: localStorage.getItem(TOKEN_STORAGE_KEY),
    user: null,
    loading: false,
    error: null
  }),
  getters: {
    isLoggedIn: (state) => Boolean(state.token),
    roles: (state) => state.user?.roles ?? [],
    menus: (state) => {
      const allowed = new Set<string>()
      for (const role of state.user?.roles ?? []) {
        for (const menu of ROLE_MENUS[role] ?? []) {
          allowed.add(menu)
        }
      }
      return allowed
    }
  },
  actions: {
    async login(username: string, password: string): Promise<boolean> {
      this.loading = true
      this.error = null
      try {
        const result = await post<LoginResult>('/auth/login', { username, password })
        const payload = decodePayload(result.token)
        this.token = result.token
        localStorage.setItem(TOKEN_STORAGE_KEY, result.token)
        this.user = {
          userId: result.userId,
          username: result.username,
          displayName: result.displayName,
          roles: payload?.roles ?? []
        }
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '登录失败'
        return false
      } finally {
        this.loading = false
      }
    },
    restore(): void {
      if (!this.token) {
        return
      }
      const payload = decodePayload(this.token)
      if (!payload || (payload.exp && payload.exp * 1000 < Date.now())) {
        this.logout()
        return
      }
      this.user = {
        userId: Number(payload.sub),
        username: payload.username ?? '',
        displayName: payload.username ?? '',
        roles: payload.roles ?? []
      }
    },
    logout(): void {
      this.token = null
      this.user = null
      localStorage.removeItem(TOKEN_STORAGE_KEY)
    },
    /** token 是否已过期（restore 之前也能判断，供路由守卫兜底）。 */
    isExpired(): boolean {
      if (!this.token) {
        return false
      }
      const payload = decodePayload(this.token)
      return !!payload?.exp && payload.exp * 1000 < Date.now()
    },
    canSee(menu: string): boolean {
      return this.menus.has(menu)
    }
  }
})
