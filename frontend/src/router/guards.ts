import type { RouteLocationNormalized, Router } from 'vue-router'
import { useAuthStore } from '../stores/auth'

/**
 * 路由守卫（AC-21）：未登录跳登录页；登录但角色不在 meta.roles 范围内跳 /403。
 *
 * UI 隐藏入口与服务端鉴权是两条防线，这里只是第一道。
 */
export function installGuards(router: Router): void {
  router.beforeEach((to: RouteLocationNormalized) => {
    const auth = useAuthStore()
    auth.restore()

    if (to.meta.public === true) {
      return true
    }
    if (!auth.isLoggedIn) {
      return { path: '/login', query: { redirect: to.fullPath } }
    }
    const roles = (to.meta.roles as string[] | undefined) ?? []
    if (roles.length > 0 && !roles.some((role) => auth.roles.includes(role))) {
      return { path: '/403', query: { from: to.fullPath } }
    }
    return true
  })

  router.afterEach((to) => {
    const title = (to.meta.title as string | undefined) ?? '产业数据库与人才需求预测'
    document.title = `${title} · 产业数据库与人才需求预测`
  })
}
