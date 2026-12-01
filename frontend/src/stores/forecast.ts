import { defineStore } from 'pinia'
import { ApiError, get } from '../api/client'
import type { ForecastResultView, ForecastView } from '../types/api'

interface ForecastState {
  snapshot: ForecastView | null
  loading: boolean
  error: string | null
}

/** 预测 Store：点估计 + 区间 + 方法说明；样本不足只展示趋势（AC-13 / INV-03）。 */
export const useForecastStore = defineStore('forecast', {
  state: (): ForecastState => ({ snapshot: null, loading: false, error: null }),
  getters: {
    results: (state): ForecastResultView[] => state.snapshot?.results ?? [],
    hasInterval: (state): boolean =>
      (state.snapshot?.results ?? []).every(
        (row) => !row.insufficient && row.lowerBound !== null && row.upperBound !== null
      ),
    insufficientCount: (state): number =>
      (state.snapshot?.results ?? []).filter((row) => row.insufficient).length,
    /** 展示文案：区间优先，样本不足时明确降级为趋势参考。 */
    label: (): ((row: ForecastResultView) => string) => (row: ForecastResultView): string => {
      if (row.insufficient || row.value === null) {
        return '趋势参考（样本不足，未给数值）'
      }
      return `${row.value}（${row.lowerBound} ~ ${row.upperBound}）`
    }
  },
  actions: {
    async load(snapshotId: number): Promise<void> {
      this.loading = true
      this.error = null
      try {
        this.snapshot = await get<ForecastView>(`/forecasts/${snapshotId}`)
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '预测结果加载失败'
      } finally {
        this.loading = false
      }
    }
  }
})
