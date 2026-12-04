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

export interface ForecastResultRow {
  id: number
  forecastYear: number
  value: number | null
  lowerBound: number | null
  upperBound: number | null
  status: string
  insufficientFlag: boolean
  methodNote: string | null
  recomputeValue: number | null
  recomputeDiff: number | null
}

/** 预测快照与结果（AC-13：数值 + 区间 + 方法说明）。 */
export interface ForecastSnapshotView {
  snapshotId: number
  snapshotNo: string
  status: string
  modelVersion: string | null
  rowCount: number
  horizonYears: number
  results: ForecastResultRow[]
}

export interface ForecastPublishRequest {
  entityType: 'JOB' | 'SKILL'
  entityId: number
  regionCode: string
  horizonYears: 1 | 2
  modelCode: string
  modelVersion: string
  dataCutoff: string
  operatorId: number
}

/** 预警（AC-15：对象、方向、幅度与判断依据）。 */
export interface AlertView {
  id: number
  alertType: string
  entityType: string
  entityId: number | null
  regionCode: string | null
  direction: 'UP' | 'DOWN'
  magnitude: number
  thresholdJson: string
  basis: string
  forecastResultId: number | null
  status: 'OPEN' | 'ACKED' | 'CLOSED' | 'FALSE_POSITIVE'
  closedBy: number | null
  closedAt: string | null
  closeReason: string | null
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
  quarantinedCount?: number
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

/** 主数据列表行（AC-05 的浏览入口）。 */
export interface PostingSummary {
  id: number
  enterpriseName: string
  jobName: string
  city: string
  publishDate: string | null
  sourceCode: string
  sourceName: string
  batchNo: string | null
}

/** 课程（TABLE-21）。 */
export interface CourseView {
  id: number
  courseCode: string
  courseName: string
}

/** 课程覆盖的知识点（AC-17）。 */
export interface CoverageItemView {
  kpId: number
  kpCode: string
  kpName: string
  coverageLevel: string
  skillIds: number[]
}

/** 课程未覆盖但被技能需要的知识点（AC-17 的缺口）。 */
export interface CoverageGapView {
  kpId: number
  kpCode: string
  kpName: string
  skillIds: number[]
}

export interface CourseCoverageResult {
  courseId: number
  courseName: string
  covered: CoverageItemView[]
  skillIds: number[]
  gaps: CoverageGapView[]
}

/** 案例资源（AC-19）。 */
export interface CaseResourceView {
  id: number
  resourceCode: string
  title: string | null
  resourceType: string | null
  versionNo: number
  status: string
  storagePath: string
  fileHash: string
  fileSize: number
  kpIds: number[]
}

/** 专业调整建议（AC-18）。 */
export interface ProposalView {
  id: number
  proposalNo: string
  academicYear: string
  proposalType: string
  title: string
  content: string
  rationale: string | null
  evidenceStatus: string
  reviewStatus: string
  versionNo: number
  createdAt: string | null
}

export interface ProposalEvidence {
  evidenceType: string
  statSnapshotId: number | null
  forecastResultId: number | null
  recordVersionId: number | null
  note: string | null
}

export interface ProposalProject {
  itemName: string
  description: string | null
  deliverable: string | null
  status: string
  sortNo: number
}
export interface AuditEntry {
  id: number
  event_time: string
  username: string | null
  event_type: string | null
  object_type: string | null
  object_id: string | null
  result: string | null
  user_id?: number | null
}

export interface UserView {
  id: number
  username: string
  displayName: string
  status: string
  roles: string[]
  lastLoginAt: string | null
}

export interface RoleView {
  id: number
  roleCode: string
  roleName: string
  roleType: string | null
  description: string | null
  permissionCount: number
}