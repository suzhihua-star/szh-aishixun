import type { TraceResponse } from '../types/api'

/** 单条招聘需求的溯源与版本链（AC-05 / AC-06 的展示样例）。 */
export const traceSample: TraceResponse = {
  postingId: 7,
  sourceId: 3,
  sourceCode: 'ZL2024',
  sourceName: '智联招聘（公开信息）',
  batchId: 12,
  batchNo: 'IMP202611300900001',
  importedAt: '2026-11-30T09:00:00',
  importedBy: 77,
  salaryMin: 10000,
  salaryMax: 14000,
  publishDate: '2024-05-20',
  dedupeKey: 'a1b2c3d4e5f60718293a4b5c6d7e8f90',
  versions: [
    {
      versionNo: 2,
      changeType: 'UPDATE',
      changedFields: '["salaryMin","salaryMax"]',
      operatorId: 77,
      createdAt: '2026-11-30T10:00:00',
      snapshot: null
    },
    {
      versionNo: 1,
      changeType: 'CREATE',
      changedFields: null,
      operatorId: 77,
      createdAt: '2026-11-30T09:00:00',
      snapshot: null
    }
  ]
}
