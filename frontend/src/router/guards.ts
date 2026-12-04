import type { RouteLocationNormalized, Router } from 'vue-router'
import { useAuthStore } from '../stores/auth'

/** 守卫只需要的最小登录态，便于在测试里直接构造（AC-21）。 */
export interface AuthSnapshot {
  isLoggedIn: boolean
  roles: string[]
  /** token 已过期：即使 token 字符串还在，也按未登录处理。 */
  expired?: boolean
}

export type GuardDecision =
  | { type: 'allow' }
  | { type: 'login'; redirect: string }
  | { type: 'forbidden'; from: string }

/**
 * 纯函数版路由裁决：未登录（或 token 过期）→ 登录页；角色不匹配 → 403。
 *
 * 抽成纯函数是为了让 35 格权限矩阵可以逐格执行，而不必挂载整个应用。
 */
export function decideNavigation(path: string, meta: Record<string, unknown>, auth: AuthSnapshot): GuardDecision {
  if (meta.public === true) {
    return { type: 'allow' }
  }
  if (!auth.isLoggedIn || auth.expired === true) {
    return { type: 'login', redirect: path }
  }
  const roles = (meta.roles as string[] | undefined) ?? []
  if (roles.length > 0 && !roles.some((role) => auth.roles.includes(role))) {
    return { type: 'forbidden', from: path }
  }
  return { type: 'allow' }
}

/**
 * 路由守卫（AC-21）：未登录跳登录页；登录但角色不在 meta.roles 范围内跳 /403。
 *
 * UI 隐藏入口与服务端鉴权是两条防线，这里只是第一道。
 */
export function installGuards(router: Router): void {
  router.beforeEach((to: RouteLocationNormalized) => {
    const auth = useAuthStore()
    auth.restore()

    const decision = decideNavigation(to.fullPath, to.meta as Record<string, unknown>, {
      isLoggedIn: auth.isLoggedIn,
      roles: auth.roles,
      expired: auth.isExpired()
    })
    if (decision.type === 'login') {
      return { path: '/login', query: { redirect: decision.redirect } }
    }
    if (decision.type === 'forbidden') {
      return { path: '/403', query: { from: decision.from } }
    }
    return true
  })

  router.afterEach((to) => {
    const title = (to.meta.title as string | undefined) ?? '产业数据库与人才需求预测'
    document.title = `${title} · 产业数据库与人才需求预测`
  })
}
