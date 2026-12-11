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
  /** 智联 CSV 只有工作城市；留空由后端区域字典补齐。 */
  province: string
  city: string
  publishDate: string
  description: string | null
  salaryMin: number | null
  salaryMax: number | null
  educationRaw?: string | null
  experienceRaw?: string | null
  postingType?: string | null
  jobCategory?: string | null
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
  entityType?: string
  entityId?: number | null
  regionCode?: string | null
  entityName?: string | null
}

/** 排行行：一个预测对象在本快照中的需求水平与增速（REQ-08 排行）。 */
export interface ForecastRankingRow {
  rank: number
  entityType: string
  entityId: number | null
  entityName: string
  regionCode: string | null
  observedPeriods: number
  lastPeriod: string | null
  lastValue: number | null
  lastAnnualized: number | null
  forecastYear: number
  forecastValue: number
  lowerBound: number | null
  upperBound: number | null
  growthRate: number
  insufficientFlag: boolean
  methodNote: string | null
}

/** 训练评估：留出回测误差，用于同一模型跨快照比较（REQ-09）。 */
export interface ForecastEvaluationView {
  modelCode: string
  modelLabel: string
  evalMethod: string
  mape: number
  mae: number
  rmse: number
  holdout: number
  entities: number
  note: string | null
}

export interface ForecastCandidateView {
  entityType: string
  entityId: number | null
  entityName: string
  observedPeriods: number
  lastPeriod: string | null
  lastValue: number | null
}

/** 预测快照与结果（AC-13：数值 + 区间 + 方法说明）。 */
export interface ForecastSnapshotView {
  snapshotId: number
  snapshotNo: string
  status: string
  modelVersion: string | null
  modelName?: string | null
  analysis?: string | null
  rowCount: number
  horizonYears: number
  entityType?: string | null
  regionCode?: string | null
  dataCutoff?: string | null
  results: ForecastResultRow[]
  history?: ForecastSeriesPoint[]
  ranking?: ForecastRankingRow[]
  evaluation?: ForecastEvaluationView | null
  advice?: ForecastAdviceView[]
}

/** 面向决策者的白话建议；level 只影响呈现语气。 */
export interface ForecastAdviceView {
  level: 'good' | 'info' | 'warn' | string
  title: string
  content: string
  basis: string
}

export interface ForecastSeriesPoint {
  period: string
  metricValue: number
}

export interface ForecastSnapshotSummary {
  snapshotId: number
  snapshotNo: string
  label: string | null
  modelCode: string | null
  modelName: string | null
  modelVersion: string | null
  entityType: 'REGION' | 'JOB' | 'SKILL' | null
  regionCode: string | null
  horizonYears: number
  status: string
  dataCutoff: string | null
  createdAt: string | null
  rowCount: number
  createdBy: number | null
  alertCount: number
  evaluationMape: number | null
  deletedAt: string | null
}

/** 预测模型目录项：前端不再手填模型编码。 */
export interface ForecastModelView {
  id: number
  modelCode: string
  modelVersion: string
  modelName: string
  algorithm: string
  provider: string
  note: string
  available: boolean
  minSample: number
  unavailableReason: string | null
}

export interface ForecastPublishRequest {
  entityType: 'JOB' | 'SKILL' | 'REGION'
  entityId: number
  regionCode: string
  horizonYears: 1 | 2
  modelCode: string
  modelVersion: string
  dataCutoff: string
  operatorId: number
}

/** 批量预测：一次训练并发布 TopN 对象，输出排行、区间与预警。 */
export interface ForecastBatchRequest {
  entityType: 'JOB' | 'SKILL' | 'REGION'
  regionCode?: string
  /** 区域维度收窄范围：city 优先；只选 province 时取省级合计行。 */
  province?: string
  city?: string
  horizonYears: 1 | 2
  modelCode: string
  modelVersion: string
  topN: number
  alertThreshold: number
  dataCutoff: string
  operatorId?: number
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
  /** 技能名/岗位名；旧接口或区域汇总可能为空。 */
  entityName?: string | null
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

/** 快照列表行（页面直接展示已生成的快照 ID）。 */
export interface StatSnapshotSummary {
  id: number
  snapshotNo: string
  metricCode: string
  status: string
  windowStart: string | null
  windowEnd: string | null
  builtAt: string | null
  province: string | null
  city: string | null
  valueCount: number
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
  majorCode?: string | null
  credit?: number | null
  hours?: number | null
  description?: string | null
  status?: string
}

/** 知识点目录项；AC-29 起携带类型/阶段/难度与关联技能，供自由维护使用。 */
export interface KnowledgePointView {
  id: number
  kpCode: string
  kpName: string
  kpType?: string | null
  stage?: string | null
  difficulty?: string | null
  description?: string | null
  status?: string
  skillIds?: number[]
}

/** 新增知识点；编码/名称必填，技能关联可选（写入 curriculum_db.skill_kp）。 */
export interface CreateKnowledgePointPayload {
  kpCode: string
  kpName: string
  kpType?: string
  stage?: string
  difficulty?: string
  description?: string
  skillIds?: number[]
}

/** 增设课程请求；课程号/名称必填，其余可选。 */
export interface CourseCreatePayload {
  courseCode: string
  courseName: string
  credit?: number | null
  hours?: number | null
  description?: string | null
  kpIds?: number[]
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
  id: number
  itemName: string
  description: string | null
  deliverable: string | null
  dueDate: string | null
  ownerId: number | null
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

/** 新增账号请求（AC-28）。 */
export interface CreateUserRequest {
  username: string
  displayName: string
  password: string
  roleCodes: string[]
}

export interface RoleView {
  id: number
  roleCode: string
  roleName: string
  roleType: string | null
  description: string | null
  permissionCount: number
}