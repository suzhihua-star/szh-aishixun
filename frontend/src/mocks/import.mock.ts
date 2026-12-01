import type { BatchView } from '../types/api'

/** 成功批次（AC-01：入库成功展示追溯字段）。 */
export const successBatch: BatchView = {
  batchId: 12,
  batchNo: 'IMP202611300900001',
  sourceId: 3,
  status: 'IMPORTED',
  totalRows: 2,
  successRows: 2,
  failedRows: 0
}

/** 行级校验失败（422，AC-02：错误明细不落脏数据）。 */
export const validationFailure = {
  code: 1001,
  message: '第 2 行薪资下限大于上限',
  data: null,
  traceId: 'trace-validation-001'
}

/** 来源未授权（403/3101，AC-01：来源准入）。 */
export const unauthorizedSource = {
  code: 3101,
  message: '数据来源未授权，无法入库',
  data: null,
  traceId: 'trace-unauthorized-002'
}

/** 需要安全管理员复核（3105，AC-25：覆盖导入）。 */
export const reviewRequired = {
  code: 3105,
  message: '该操作需要安全管理员复核',
  data: null,
  traceId: 'trace-review-003'
}
