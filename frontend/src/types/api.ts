/**
 * 与后端 DTO 对齐的类型（T045）。
 *
 * 字段以 docs/api-contract.md 与各服务 Controller 为准；可空的字段在类型里显式允许 null，
 * 前端展示层据此决定占位文案。
 */

export interface ApiEnvelope<T> {
  code: number
  message: string
  data: T | null
  traceId: string
}

export interface PageResult<T> {
  items: T[]
  total: number
}

export interface SourceView {
  id: number
  code: string
  name: string
  type: string
  authorized: boolean
  authorizationDate: string | null
  status: string
  complianceNote: string | null
}

export interface ImportRowRequest {
  rowNo: number
  enterpriseName: string
  jobName: string
  province: string
  city: string
  publishDate: string
  description: string | null
  salaryMin: number | null
  salaryMax: number | null
}

export interface ImportRequest {
  sourceId?: number
  sourceCode?: string
  fileName: string
  fileHash: string
  rows: ImportRowRequest[]
}

export interface BatchView {
  batchId: number
  batchNo: string
  sourceId: number
  status: string
  totalRows: number
  successRows: number
  failedRows: number
}

export interface VersionView {
  versionNo: number
  changeType: string
  changedFields: string | null
  operatorId: number | null
  createdAt: string
  snapshot: string | null
}

export interface TraceResponse {
  postingId: number
  sourceId: number
  sourceCode: string
  sourceName: string
  batchId: number | null
  batchNo: string | null
  importedAt: string | null
  importedBy: number | null
  salaryMin: number | null
  salaryMax: number | null
  publishDate: string | null
  dedupeKey: string
  versions: VersionView[]
}

export interface ForecastView {
  snapshotId: number
  modelId: number
  status: string
  horizonYears: number
  sampleSize: number
  results: ForecastResultView[]
}

export interface ForecastResultView {
  entityType: string
  entityId: number
  regionCode: string
  forecastYear: number
  value: number | null
  lowerBound: number | null
  upperBound: number | null
  insufficient: boolean
  methodNote: string
}

export type ReviewStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

export interface ReviewView {
  id: number
  status: ReviewStatus
  reviewType: string
  reason: string | null
  reviewedBy: number | null
}

/** 技能主数据（复核页列表，T052）。 */
export interface SkillView {
  id: number
  skillCode: string
  skillName: string
  skillType: string
  status: 'PENDING' | 'ACTIVE' | 'MERGED' | 'DISABLED'
  mergedIntoId: number | null
  versionNo: number
  aliasCount: number
}

/** 统计数值（对应 stat_result，T032）。 */
export interface StatValueView {
  entityType: string
  entityId: number
  regionCode: string
  period: string
  metricValue: number
  rankNo: number | null
}

/** 统计快照（AC-12：数值可回溯到参与计算的批次）。 */
export interface StatSnapshotView {
  id: number
  snapshotNo: string
  metricCode: string
  status: string
  windowStart: string | null
  windowEnd: string | null
  sourceBatchIds: number[]
  values: StatValueView[]
}

/** 待复核的 AI 抽取结果（AC-08）。 */
export interface PendingResultView {
  id: number
  taskId: number
  jobId: number
  postingId: number | null
  candidateText: string
  skillId: number | null
  candidateType: string | null
  confidence: string | null
  fieldRisk: 'KEY' | 'LOW'
  reviewStatus: ReviewStatus
  modelVersion: string
}
