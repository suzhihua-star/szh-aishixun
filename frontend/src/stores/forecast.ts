import { defineStore } from 'pinia'
import { ApiError, del, get, post, put } from '../api/client'
import type {
  AlertView,
  ForecastBatchRequest,
  ForecastCandidateView,
  ForecastEvaluationView,
  ForecastModelView,
  ForecastPublishRequest,
  ForecastResultRow,
  ForecastSeriesPoint,
  ForecastSnapshotSummary,
  ForecastSnapshotView
} from '../types/api'

interface ForecastState {
  snapshot: ForecastSnapshotView | null
  snapshots: ForecastSnapshotSummary[]
  managedSnapshots: ForecastSnapshotSummary[]
  models: ForecastModelView[]
  candidates: ForecastCandidateView[]
  series: ForecastSeriesPoint[]
  alerts: AlertView[]
  loading: boolean
  error: string | null
}

/**
 * 预测 Store：批量发布、读取、复算、候选与预警（AC-13 / AC-15 / REQ-08）。
 *
 * <p>预测结果必须同时给出数值、区间与方法说明；样本不足的对象降级为「趋势参考」，
 * 既不进入数值排行，也不触发预警。
 */
export const useForecastStore = defineStore('forecast', {
  state: (): ForecastState => ({
    snapshot: null,
    snapshots: [],
    managedSnapshots: [],
    models: [],
    candidates: [],
    series: [],
    alerts: [],
    loading: false,
    error: null
  }),
  getters: {
    results: (state): ForecastResultRow[] => state.snapshot?.results ?? [],
    /** 批量排行（REQ-08）：对象级需求水平与增速。 */
    rankRows: (state) => state.snapshot?.ranking ?? [],
    evaluation: (state): ForecastEvaluationView | null => state.snapshot?.evaluation ?? null,
    /** 排行：有数值的按降序在前，样本不足（无点估计）排在后。 */
    ranking: (state): ForecastResultRow[] =>
      [...(state.snapshot?.results ?? [])].sort((left, right) => {
        const leftValue = left.value ?? Number.NEGATIVE_INFINITY
        const rightValue = right.value ?? Number.NEGATIVE_INFINITY
        return rightValue - leftValue || left.forecastYear - right.forecastYear
      }),
    hasInterval: (state): boolean =>
      (state.snapshot?.results ?? []).every(
        (row) => !row.insufficientFlag && row.lowerBound !== null && row.upperBound !== null
      ),
    insufficientCount: (state): number =>
      (state.snapshot?.results ?? []).filter((row) => row.insufficientFlag).length,
    /** 展示文案：区间优先，样本不足时明确降级为趋势参考（AC-13 / AC-14）。 */
    label: (): ((row: ForecastResultRow) => string) => (row: ForecastResultRow): string => {
      if (row.insufficientFlag || row.value === null) {
        return '趋势参考（样本不足，未给数值）'
      }
      return `${row.value}（${row.lowerBound} ~ ${row.upperBound}）`
    }
  },
  actions: {
    async loadModels(): Promise<void> {
      this.error = null
      try {
        this.models = await get<ForecastModelView[]>('/forecasts/models')
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '预测模型目录加载失败'
      }
    },
    async loadSnapshots(
      filters: { entityType?: string; status?: string; keyword?: string; limit?: number } = {}
    ): Promise<void> {
      this.error = null
      try {
        const params: Record<string, string | number> = {}
        if (filters.entityType) params.entityType = filters.entityType
        if (filters.status) params.status = filters.status
        if (filters.keyword) params.keyword = filters.keyword
        if (filters.limit) params.limit = filters.limit
        this.snapshots = await get<ForecastSnapshotSummary[]>('/forecasts', params)
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '预测快照列表加载失败'
      }
    },
    async loadManagedSnapshots(
      filters: { entityType?: string; status?: string; keyword?: string; limit?: number } = {}
    ): Promise<void> {
      this.error = null
      try {
        const params: Record<string, string | number> = {}
        if (filters.entityType) params.entityType = filters.entityType
        if (filters.status) params.status = filters.status
        if (filters.keyword) params.keyword = filters.keyword
        if (filters.limit) params.limit = filters.limit
        this.managedSnapshots = await get<ForecastSnapshotSummary[]>('/forecasts', params)
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '快照管理列表加载失败'
      }
    },
    async renameSnapshot(snapshotId: number, label: string): Promise<boolean> {
      this.error = null
      try {
        const updated = await put<ForecastSnapshotSummary>(
          `/forecasts/${snapshotId}/label?operatorId=0`,
          { label }
        )
        for (const list of [this.snapshots, this.managedSnapshots]) {
          const index = list.findIndex((item) => item.snapshotId === snapshotId)
          if (index >= 0) list.splice(index, 1, updated)
        }
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '快照备注修改失败'
        return false
      }
    },
    async deleteSnapshot(snapshotId: number): Promise<boolean> {
      this.error = null
      try {
        await del(`/forecasts/${snapshotId}`, { operatorId: 0 })
        if (this.snapshot?.snapshotId === snapshotId) this.snapshot = null
        await this.loadSnapshots()
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '快照删除失败'
        return false
      }
    },
    async loadCandidates(
      entityType: 'JOB' | 'SKILL' | 'REGION',
      limit = 30,
      filters: { province?: string; city?: string } = {}
    ): Promise<void> {
      this.error = null
      try {
        this.candidates = await get<ForecastCandidateView[]>('/forecasts/candidates', {
          entityType,
          limit,
          province: filters.province,
          city: filters.city
        })
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '预测对象候选加载失败'
      }
    },
    async publish(request: ForecastPublishRequest): Promise<boolean> {
      this.loading = true
      this.error = null
      try {
        this.snapshot = await post<ForecastSnapshotView>('/forecasts/publish', request)
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '预测发布失败'
        return false
      } finally {
        this.loading = false
      }
    },
    /** 批量预测：一次训练 TopN 对象并落排行/评估/预警；返回视图供多维度面板分槽展示。 */
    async publishBatch(request: ForecastBatchRequest): Promise<ForecastSnapshotView | null> {
      this.loading = true
      this.error = null
      try {
        this.snapshot = await post<ForecastSnapshotView>('/forecasts/batch', request)
        return this.snapshot
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '批量预测失败'
        return null
      } finally {
        this.loading = false
      }
    },
    async load(snapshotId: number): Promise<ForecastSnapshotView | null> {
      this.loading = true
      this.error = null
      try {
        this.snapshot = await get<ForecastSnapshotView>(`/forecasts/${snapshotId}`)
        return this.snapshot
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '预测结果加载失败'
        return null
      } finally {
        this.loading = false
      }
    },
    /** 趋势图数据：历史序列与快照解耦，点选排行行时按需读取。 */
    async fetchSeries(
      snapshotId: number,
      entityType: string,
      entityId: number | null,
      regionCode: string | null
    ): Promise<ForecastSeriesPoint[]> {
      this.error = null
      try {
        return await get<ForecastSeriesPoint[]>(`/forecasts/${snapshotId}/series`, {
          entityType,
          entityId,
          regionCode
        })
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '历史序列加载失败'
        return []
      }
    },
    async loadSeries(entityType: string, entityId: number | null, regionCode: string | null): Promise<void> {
      this.series = await this.fetchSeries(this.snapshot?.snapshotId ?? 0, entityType, entityId, regionCode)
    },
    /** 复算只读 forecast_input_series 物理副本，随后重新读取结果。 */
    async recalc(snapshotId: number): Promise<void> {
      this.loading = true
      this.error = null
      try {
        await post<Record<string, unknown>>(`/forecasts/${snapshotId}/recalc`)
        this.snapshot = await get<ForecastSnapshotView>(`/forecasts/${snapshotId}`)
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '预测复算失败'
      } finally {
        this.loading = false
      }
    },
    async loadAlerts(status = 'OPEN'): Promise<void> {
      this.loading = true
      this.error = null
      try {
        this.alerts = await get<AlertView[]>('/alerts', { status, limit: 100 })
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '预警清单加载失败'
      } finally {
        this.loading = false
      }
    },
    async closeAlert(alertId: number, reason: string): Promise<boolean> {
      this.error = null
      try {
        const updated = await post<AlertView>(`/alerts/${alertId}/close`, { reason })
        this.alerts = this.alerts.map((alert) => (alert.id === updated.id ? updated : alert))
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '预警关闭失败'
        return false
      }
    }
  }
})
