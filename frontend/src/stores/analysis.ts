import { defineStore } from 'pinia'
import { ApiError, del, get, post } from '../api/client'
import type { StatSnapshotSummary, StatSnapshotView, StatValueView } from '../types/api'

/** 指标码与展示名（后端 metric_code 的当前取值）。 */
export const METRICS: Array<{ code: string; label: string }> = [
  { code: 'SKILL_HEAT', label: '技能热度' },
  { code: 'JOB_HEAT', label: '岗位热度' },
  { code: 'SKILL_TREND', label: '技能趋势' },
  { code: 'POSTING_TREND', label: '招聘需求趋势' }
]

/** 趋势选择器里的“全部对象合计”哨兵值，不可能是真实的 entityKey。 */
export const TREND_ALL = '__all__'

export interface HeatCell {
  period: string
  value: number
  intensity: number
}

export interface HeatRow {
  key: string
  label: string
  cells: HeatCell[]
}

export interface TrendPoint {
  period: string
  value: number
}

export interface GraphNode {
  id: string
  label: string
  kind: 'entity' | 'region'
}

export interface GraphEdge {
  from: string
  to: string
  weight: number
}

export function entityKey(value: StatValueView): string {
  return `${value.entityType}#${value.entityId}`
}

function entityLabel(value: StatValueView): string {
  if (value.entityType === 'REGION') {
    return value.regionCode
  }
  if (value.entityName) {
    return value.entityName
  }
  const type = value.entityType === 'SKILL' ? '技能' : value.entityType === 'JOB' ? '岗位' : value.entityType
  return `${type} #${value.entityId}`
}

export function periodsOf(values: StatValueView[]): string[] {
  return Array.from(new Set(values.map((value) => value.period))).sort()
}

/** 快照 period 为 YYYY-MM-DD（月度取当月 1 日），图上只展示到月；兼容旧快照的非日期标签。 */
export function formatPeriod(period: string): string {
  return /^\d{4}-\d{2}-\d{2}$/.test(period) ? period.slice(0, 7) : period
}

function sumBy(values: StatValueView[]): Map<string, number> {
  const totals = new Map<string, number>()
  for (const value of values) {
    const key = entityKey(value)
    totals.set(key, (totals.get(key) ?? 0) + value.metricValue)
  }
  return totals
}

function topKeys(values: StatValueView[], limit: number): string[] {
  return Array.from(sumBy(values).entries())
    .sort((left, right) => right[1] - left[1] || left[0].localeCompare(right[0]))
    .slice(0, limit)
    .map(([key]) => key)
}

function labelOf(values: StatValueView[], key: string): string {
  const hit = values.find((value) => entityKey(value) === key)
  return hit ? entityLabel(hit) : key
}

/**
 * 热力图：行 = 数值最高的对象，列 = 时间期；强度按全表最大值归一（AC-12 的排序结果）。
 * 单元格缺失补 0，保证每行列数一致。
 */
export function buildHeatRows(values: StatValueView[], periods: string[], limit = 8): HeatRow[] {
  if (values.length === 0 || periods.length === 0) {
    return []
  }
  const max = Math.max(1, ...values.map((value) => value.metricValue))
  const keys = topKeys(values, limit)
  const cells = new Map<string, number>()
  for (const value of values) {
    const cellKey = `${entityKey(value)}|${value.period}`
    cells.set(cellKey, (cells.get(cellKey) ?? 0) + value.metricValue)
  }
  return keys.map((key) => ({
    key,
    label: labelOf(values, key),
    cells: periods.map((period) => {
      const value = cells.get(`${key}|${period}`) ?? 0
      return { period, value, intensity: value / max }
    })
  }))
}

/** 趋势线：单个对象按时间期求和后排序；无数据返回空数组。 */
export function buildTrend(values: StatValueView[], key: string): TrendPoint[] {
  const points = new Map<string, number>()
  for (const value of values) {
    if (entityKey(value) !== key) {
      continue
    }
    points.set(value.period, (points.get(value.period) ?? 0) + value.metricValue)
  }
  return Array.from(points.entries())
    .map(([period, total]) => ({ period, value: total }))
    .sort((left, right) => left.period.localeCompare(right.period))
}

/**
 * 全部对象合计趋势：招聘需求趋势每期只有一个区域汇总对象；技能趋势在数据稀疏时
 * 单个技能可能只出现一期，页面需要一条“总量”曲线兜底，因此统一按期求和。
 */
export function buildTotalTrend(values: StatValueView[]): TrendPoint[] {
  const points = new Map<string, number>()
  for (const value of values) {
    points.set(value.period, (points.get(value.period) ?? 0) + value.metricValue)
  }
  return Array.from(points.entries())
    .map(([period, total]) => ({ period, value: total }))
    .sort((left, right) => left.period.localeCompare(right.period))
}

/** 招聘需求趋势：与总量趋势同一口径，保留独立名称让调用方语义清晰。 */
export function buildPostingTrend(values: StatValueView[]): TrendPoint[] {
  return buildTotalTrend(values)
}

/**
 * 关联网络：把数值最高的若干对象与其所在区域连成二部图，边权为该组合的数值合计。
 * 这不是统计相关分析，只用于把「对象—区域」关系可视化，口径在页面上写明。
 */
export function buildAssociation(
  values: StatValueView[],
  limit = 6
): { nodes: GraphNode[]; edges: GraphEdge[] } {
  const keys = topKeys(values, limit)
  if (keys.length === 0) {
    return { nodes: [], edges: [] }
  }
  const nodeSet = new Map<string, GraphNode>()
  const edges = new Map<string, GraphEdge>()
  for (const value of values) {
    const key = entityKey(value)
    if (!keys.includes(key)) {
      continue
    }
    const entityNode = nodeSet.get(key) ?? { id: key, label: entityLabel(value), kind: 'entity' as const }
    nodeSet.set(key, entityNode)
    const regionId = `region:${value.regionCode}`
    if (!nodeSet.has(regionId)) {
      nodeSet.set(regionId, { id: regionId, label: value.regionCode, kind: 'region' })
    }
    const edgeKey = `${key}->${regionId}`
    const existing = edges.get(edgeKey)
    if (existing) {
      existing.weight += value.metricValue
    } else {
      edges.set(edgeKey, { from: key, to: regionId, weight: value.metricValue })
    }
  }
  return { nodes: Array.from(nodeSet.values()), edges: Array.from(edges.values()) }
}

export interface AnalysisFilters {
  metricCode: string
  province: string
  city: string
  windowStart: string
  windowEnd: string
}

interface AnalysisState {
  snapshot: StatSnapshotView | null
  snapshots: StatSnapshotSummary[]
  loading: boolean
  error: string | null
  filters: AnalysisFilters
}

/** 分析 Store：生成/加载统计快照，派生热力图、趋势线与关联网络（AC-12）。 */
export const useAnalysisStore = defineStore('analysis', {
  state: (): AnalysisState => ({
    snapshot: null,
    snapshots: [],
    loading: false,
    error: null,
    filters: { metricCode: 'SKILL_HEAT', province: '江苏省', city: '南京', windowStart: '', windowEnd: '' }
  }),
  getters: {
    values: (state): StatValueView[] =>
      [...(state.snapshot?.values ?? [])].sort((left, right) => right.metricValue - left.metricValue),
    periods: (state): string[] => periodsOf(state.snapshot?.values ?? []),
    regions: (state): string[] =>
      Array.from(new Set((state.snapshot?.values ?? []).map((value) => value.regionCode))).sort(),
    heatRows: (state): HeatRow[] =>
      buildHeatRows(state.snapshot?.values ?? [], periodsOf(state.snapshot?.values ?? [])),
    trend:
      (state) =>
      (key: string): TrendPoint[] =>
        buildTrend(state.snapshot?.values ?? [], key),
    postingTrend: (state): TrendPoint[] => buildPostingTrend(state.snapshot?.values ?? []),
    totalTrend: (state): TrendPoint[] => buildTotalTrend(state.snapshot?.values ?? []),
    association: (state): { nodes: GraphNode[]; edges: GraphEdge[] } =>
      buildAssociation(state.snapshot?.values ?? []),
    /** 口径说明：指标、范围、窗口与批次回溯入口（AC-12 完成判据）。 */
    scopeNote: (state): string => {
      const snapshot = state.snapshot
      if (!snapshot) {
        return ''
      }
      const metric = METRICS.find((item) => item.code === snapshot.metricCode)?.label ?? snapshot.metricCode
      const scope = [state.filters.province, state.filters.city].filter(Boolean).join(' / ') || '全部区域'
      const window = [snapshot.windowStart ?? '不限', snapshot.windowEnd ?? '不限'].join(' ~ ')
      return `${metric}；范围：${scope}；窗口：${window}；快照号：${snapshot.snapshotNo}；状态：${snapshot.status}；隔离 ${snapshot.quarantinedCount ?? 0} 条未计入（INV-09）。`
    }
  },
  actions: {
    async listSnapshots(): Promise<void> {
      try {
        this.snapshots = await get<StatSnapshotSummary[]>('/stats/snapshots')
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '快照列表加载失败'
      }
    },
    async deleteSnapshot(snapshotId: number): Promise<void> {
      this.loading = true
      this.error = null
      try {
        await del<void>(`/stats/snapshots/${snapshotId}`)
        if (this.snapshot?.id === snapshotId) {
          this.snapshot = null
        }
        this.snapshots = await get<StatSnapshotSummary[]>('/stats/snapshots')
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '快照删除失败'
      } finally {
        this.loading = false
      }
    },
    async build(): Promise<void> {
      this.loading = true
      this.error = null
      try {
        this.snapshot = await post<StatSnapshotView>('/stats/snapshots', {
          metricCode: this.filters.metricCode,
          province: this.filters.province || null,
          city: this.filters.city || null,
          windowStart: this.filters.windowStart || null,
          windowEnd: this.filters.windowEnd || null,
          operatorId: 0
        })
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '统计快照生成失败'
      } finally {
        this.loading = false
      }
    },
    async load(snapshotId: number): Promise<void> {
      this.loading = true
      this.error = null
      try {
        this.snapshot = await get<StatSnapshotView>(`/stats/snapshots/${snapshotId}`)
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '统计快照加载失败'
      } finally {
        this.loading = false
      }
    }
  }
})
