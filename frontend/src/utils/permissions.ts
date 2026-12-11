/**
 * 前端权限判断：只负责入口可见性，最终仍由服务端二次校验（AC-21）。
 *
 * <p>权限矩阵中 source_manage 仅授予 SYSTEM_ADMIN；安全管理员与数据分析员可查看来源，
 * 但不能执行授权，避免把「查看」误当成「授权」。
 */
export const SYSTEM_ADMIN_ROLE = 'SYSTEM_ADMIN'

export function canAuthorizeSource(roles: readonly string[]): boolean {
  return roles.includes(SYSTEM_ADMIN_ROLE)
}
