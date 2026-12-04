import { describe, expect, it } from 'vitest'
import { decideNavigation, type AuthSnapshot } from './guards'

/**
 * 35 格权限矩阵的可执行副本（AC-21）。
 *
 * 行 = 5 个非管理员角色，列 = 7 个关键动作/页面；
 * 每格断言无登录态放行、越权时跳 403，与 docs/ops/permission-matrix.md 一一对应。
 */
const ROUTES: Array<{ path: string; label: string; meta: Record<string, unknown> }> = [
  { path: '/sources', label: '数据源', meta: { roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'DATA_ANALYST'] } },
  { path: '/imports', label: '导入', meta: { roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'TEACHER'] } },
  { path: '/masterdata', label: '主数据', meta: {} },
  {
    path: '/analysis',
    label: '统计分析',
    meta: { roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'DATA_ANALYST', 'MAJOR_LEAD', 'TEACHER'] }
  },
  { path: '/forecast', label: '预测', meta: {} },
  { path: '/reviews', label: '复核', meta: { roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'MAJOR_LEAD'] } },
  { path: '/audit', label: '审计', meta: { roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'AUDITOR'] } }
]

const ROLES = ['SAFETY_ADMIN', 'AUDITOR', 'MAJOR_LEAD', 'TEACHER', 'DATA_ANALYST']

function snapshot(role: string): AuthSnapshot {
  return { isLoggedIn: true, roles: [role] }
}

describe('路由守卫（AC-21）', () => {
  it('五类角色 × 七个动作共 35 格：允许与拒绝都不留空', () => {
    let allowed = 0
    let denied = 0
    for (const role of ROLES) {
      for (const route of ROUTES) {
        const declared = (route.meta.roles as string[] | undefined) ?? []
        const expectedAllowed = declared.length === 0 || declared.includes(role)
        const decision = decideNavigation(route.path, route.meta, snapshot(role))
        if (expectedAllowed) {
          expect(decision, `${role} 访问 ${route.label} 应放行`).toEqual({ type: 'allow' })
          allowed += 1
        } else {
          expect(decision, `${role} 访问 ${route.label} 应被拒绝`).toEqual({
            type: 'forbidden',
            from: route.path
          })
          denied += 1
        }
      }
    }
    expect(allowed + denied).toBe(35)
    expect(allowed).toBe(22)
    expect(denied).toBe(13)
  })

  it('未登录访问受限页面跳登录并带上回跳地址', () => {
    const decision = decideNavigation('/audit', { roles: ['AUDITOR'] }, { isLoggedIn: false, roles: [] })
    expect(decision).toEqual({ type: 'login', redirect: '/audit' })
  })

  it('token 已过期按未登录处理', () => {
    const decision = decideNavigation('/audit', { roles: ['AUDITOR'] }, {
      isLoggedIn: true,
      roles: ['AUDITOR'],
      expired: true
    })
    expect(decision.type).toBe('login')
  })

  it('公开页面（登录/404）不拦截', () => {
    expect(decideNavigation('/login', { public: true }, { isLoggedIn: false, roles: [] })).toEqual({ type: 'allow' })
  })

  it('系统管理员访问全部动作放行', () => {
    for (const route of ROUTES) {
      expect(decideNavigation(route.path, route.meta, snapshot('SYSTEM_ADMIN')).type).toBe('allow')
    }
  })

  it('审计员只读：仅主数据与审计可进', () => {
    expect(decideNavigation('/masterdata', {}, snapshot('AUDITOR')).type).toBe('allow')
    expect(decideNavigation('/audit', ROUTES[6].meta, snapshot('AUDITOR')).type).toBe('allow')
    expect(decideNavigation('/imports', ROUTES[1].meta, snapshot('AUDITOR')).type).toBe('forbidden')
  })
})
