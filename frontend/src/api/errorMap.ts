/**
 * 业务码到用户文案的映射（T045 初版，T058 补齐「为什么 + 怎么办」）。
 *
 * 覆盖 docs/api-contract.md §3 的全部业务码；未知码只给通用说明与重试建议，
 * 绝不把后端原始 message 或英文 HTTP 文案直接抛给用户当唯一解释。
 */

/** 一条错误提示：标题、原因（为什么）、处理建议（怎么办）。 */
export interface ErrorHint {
  /** 稳定标识：业务码，或 HTTP 状态码（网络错误为 -1）。 */
  key: number
  title: string
  reason: string
  action: string
}

const HINTS: Record<number, Omit<ErrorHint, 'key'>> = {
  1001: {
    title: '请求参数不合法',
    reason: '提交的数据格式或取值不符合接口要求。',
    action: '检查输入内容（尤其是日期、数字与必填项）后重新提交。'
  },
  1002: {
    title: '字段校验未通过',
    reason: '有字段未通过服务端校验规则。',
    action: '按表单提示修正标红字段，再试一次。'
  },
  1003: {
    title: '文件超出大小限制',
    reason: '上传文件超过服务允许的大小。',
    action: '压缩或拆分文件（CSV 导入上限 50MB、案例资源 5MB、数据集 20MB）后重试。'
  },
  2001: {
    title: '登录已过期',
    reason: '令牌失效或未登录，无法继续操作。',
    action: '重新登录后再继续；未保存的输入会丢失。'
  },
  2002: {
    title: '没有访问该功能的权限',
    reason: '当前账号的角色未被授予该页面或接口。',
    action: '联系系统管理员调整角色，或返回有权限的页面。'
  },
  2003: {
    title: '角色无权执行该操作',
    reason: '当前角色不满足该操作的角色要求。',
    action: '改用具备权限的账号，或请管理员授权。'
  },
  2004: {
    title: '不能复核自己提交的请求',
    reason: '双人复核要求发起人与复核人不同。',
    action: '请另一位安全管理员处理这条复核单。'
  },
  2005: {
    title: '请求过于频繁',
    reason: '同一来源在短时间内请求过多，已触发限流。',
    action: '等待约一分钟再试，避免连续刷新。'
  },
  3001: {
    title: '数据不存在或已被移除',
    reason: '目标记录可能已被删除，或 ID 不属于当前数据范围。',
    action: '返回列表刷新后再选；确认 ID 与来源是否正确。'
  },
  3002: {
    title: '数据状态已变化',
    reason: '记录在你操作前已被其他会话修改（例如已复核、已发布）。',
    action: '刷新页面查看最新状态后再决定是否重试。'
  },
  3003: {
    title: '数据重复',
    reason: '唯一编码、名称或文件指纹与已有记录冲突。',
    action: '改用新的编码/名称；同一文件重复导入会返回既有批次。'
  },
  3101: {
    title: '数据来源未授权，无法入库',
    reason: '该来源未完成授权登记，或授权已过期。',
    action: '先在「数据来源」完成授权登记，再重新导入。'
  },
  3102: {
    title: '关键字段尚未复核，暂不能统计',
    reason: '关键字段必须人工复核后才进入统计口径。',
    action: '到「技能复核」处理待复核结果后重新统计。'
  },
  3103: {
    title: '样本不足，暂不能给出预测',
    reason: '可用数据点少于模型下限（30 个样本），点估计不可靠。',
    action: '扩大时间窗口或导入更多批次；也可只看趋势与「仅供参考」说明。'
  },
  3104: {
    title: '缺少可追溯的依据',
    reason: '建议必须同时关联统计快照与预测结果，当前依据链不完整。',
    action: '先生成 READY 统计快照并发布预测，再生成年度建议。'
  },
  3105: {
    title: '该操作需要安全管理员复核',
    reason: '覆盖导入等高风险动作必须先登记复核单。',
    action: '提交后等待安全管理员在「待复核」处理，通过后才会生效。'
  },
  4001: {
    title: '审计服务不可用，操作已拒绝',
    reason: '审计日志写入失败时系统按不变量拒绝继续执行。',
    action: '稍后重试；若持续出现，联系运维检查数据库与审计表触发器。'
  },
  4002: {
    title: 'AI 服务暂不可用',
    reason: '模型网关超时或返回错误，本次抽取/预测未产生结果。',
    action: '稍后重试；任务会退回队列，可重新领取。'
  },
  4003: {
    title: '存储服务暂不可用',
    reason: '文件存储或数据库暂时不可达。',
    action: '检查服务状态后重试，避免重复上传。'
  },
  5000: {
    title: '服务内部错误',
    reason: '服务端出现未预期异常，本次请求未完成。',
    action: '稍后重试；持续失败请把页面上的 traceId 提供给管理员。'
  }
}

const HTTP_HINTS: Record<number, Omit<ErrorHint, 'key'>> = {
  400: {
    title: '请求参数不合法',
    reason: '请求格式或字段不满足接口要求。',
    action: '检查表单与查询条件后重试。'
  },
  401: {
    title: '登录已过期',
    reason: '令牌失效，服务端无法确认身份。',
    action: '重新登录后再继续。'
  },
  403: {
    title: '没有访问权限',
    reason: '当前账号的角色不允许该操作。',
    action: '联系管理员授权，或改用有权限的账号。'
  },
  404: {
    title: '页面或数据不存在',
    reason: '地址可能已变更，或记录已被移除。',
    action: '返回上一页或列表刷新后重新进入。'
  },
  409: {
    title: '数据状态冲突',
    reason: '记录在你操作前已被其他会话修改。',
    action: '刷新后查看最新状态再决定是否重试。'
  },
  413: {
    title: '文件超出大小限制',
    reason: '上传内容超过服务允许的大小。',
    action: '压缩文件或分批上传。'
  },
  422: {
    title: '业务规则未满足',
    reason: '请求本身合法，但触发了业务前置条件（授权、复核、样本量等）。',
    action: '按提示补齐前置条件后重试。'
  },
  429: {
    title: '请求过于频繁',
    reason: '触发限流保护。',
    action: '等待约一分钟再试。'
  },
  500: {
    title: '服务内部错误',
    reason: '服务端出现未预期异常。',
    action: '稍后重试；持续失败请把 traceId 提供给管理员。'
  },
  503: {
    title: '服务暂时不可用',
    reason: '下游依赖（审计、AI、存储）不可用，系统拒绝执行以免数据不一致。',
    action: '稍后重试；如持续出现请联系运维。'
  }
}

const GENERIC: Omit<ErrorHint, 'key'> = {
  title: '请求未能完成',
  reason: '网络异常或服务暂时不可达。',
  action: '检查网络与服务状态后重试；持续失败请把 traceId 提供给管理员。'
}

function withKey(key: number, hint: Omit<ErrorHint, 'key'>): ErrorHint {
  return { key, ...hint }
}

/** 业务码提示；未登记的业务码给通用说明，不暴露原始码。 */
export function hintForCode(code: number): ErrorHint {
  const hint = HINTS[code]
  return hint ? withKey(code, hint) : withKey(-1, GENERIC)
}

/** HTTP 状态码提示；未登记的状态码给通用说明。 */
export function hintForHttp(status: number): ErrorHint {
  const hint = HTTP_HINTS[status]
  return hint ? withKey(status, hint) : withKey(-1, GENERIC)
}

/** 兼容旧调用：只取标题。 */
export function messageForCode(code: number): string {
  return hintForCode(code).title
}

/** 兼容旧调用：优先业务码，其次 HTTP 状态码。 */
export function messageForHttp(status: number, businessCode?: number): string {
  return businessCode !== undefined ? messageForCode(businessCode) : hintForHttp(status).title
}

export const knownBusinessCodes = Object.keys(HINTS).map(Number)
