import { defineStore } from 'pinia'
import { ApiError, get, post } from '../api/client'
import type { AlertView, ForecastPublishRequest, ForecastResultRow, ForecastSnapshotView } from '../types/api'

interface ForecastState {
  snapshot: ForecastSnapshotView | null
  alerts: AlertView[]
  loading: boolean
  error: string | null
}

/**
 * 预测 Store：发布、读取、复算与预警（AC-13 / AC-15）。
 *
 * <p>预测结果必须同时给出数值、区间与方法说明；样本不足的行降级为「趋势参考」。
 */
export const useForecastStore = defineStore('forecast', {
  state: (): ForecastState => ({ snapshot: null, alerts: [], loading: false, error: null }),
  getters: {
    results: (state): ForecastResultRow[] => state.snapshot?.results ?? [],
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
    async load(snapshotId: number): Promise<void> {
      this.loading = true
      this.error = null
      try {
        this.snapshot = await get<ForecastSnapshotView>(`/forecasts/${snapshotId}`)
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '预测结果加载失败'
      } finally {
        this.loading = false
      }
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
