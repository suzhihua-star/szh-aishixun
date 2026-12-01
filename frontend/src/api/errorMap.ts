/**
 * 业务码到用户文案的映射（T045）。
 *
 * 覆盖 docs/api-contract.md §3 的全部业务码；未知码回退到 HTTP 状态文案，
 * 绝不把后端原始 message 直接抛给用户当唯一解释。
 */
const MESSAGES: Record<number, string> = {
  0: '成功',
  1001: '请求参数不合法',
  1002: '字段校验未通过',
  1003: '文件超出大小限制',
  2001: '登录已过期，请重新登录',
  2002: '没有访问该功能的权限',
  2003: '角色无权执行该操作',
  2004: '不能复核自己提交的请求',
  2005: '请求过于频繁，请稍后再试',
  3001: '数据不存在或已被移除',
  3002: '数据状态已变化，请刷新后重试',
  3003: '数据重复',
  3101: '数据来源未授权，无法入库',
  3102: '关键字段尚未复核，暂不能统计',
  3103: '样本不足，暂不能给出预测',
  3104: '缺少可追溯的依据',
  3105: '该操作需要安全管理员复核',
  4001: '审计服务不可用，操作已拒绝',
  4002: 'AI 服务暂不可用',
  4003: '存储服务暂不可用',
  5000: '服务内部错误'
}

const HTTP_FALLBACK: Record<number, string> = {
  400: '请求参数不合法',
  401: '登录已过期，请重新登录',
  403: '没有访问该功能的权限',
  404: '数据不存在或已被移除',
  409: '数据状态已变化，请刷新后重试',
  413: '文件超出大小限制',
  429: '请求过于频繁，请稍后再试',
  503: '服务暂时不可用'
}

export function messageForCode(code: number): string {
  return MESSAGES[code] ?? HTTP_FALLBACK[code] ?? `请求失败（业务码 ${code}）`
}

export function messageForHttp(status: number, businessCode?: number): string {
  if (businessCode !== undefined) {
    return messageForCode(businessCode)
  }
  return HTTP_FALLBACK[status] ?? `请求失败（HTTP ${status}）`
}

export const knownBusinessCodes = Object.keys(MESSAGES).map(Number)
