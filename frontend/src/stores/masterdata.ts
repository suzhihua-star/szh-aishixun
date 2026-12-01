import { defineStore } from 'pinia'
import { ApiError, get } from '../api/client'
import type { TraceResponse } from '../types/api'

interface MasterDataState {
  trace: TraceResponse | null
  loading: boolean
  error: string | null
}

/** 主数据 Store：单条记录的溯源与版本链（AC-05 / AC-06）。 */
export const useMasterDataStore = defineStore('masterdata', {
  state: (): MasterDataState => ({ trace: null, loading: false, error: null }),
  getters: {
    /** 版本号从新到旧，供时间线组件直接渲染。 */
    versions: (state) =>
      [...(state.trace?.versions ?? [])].sort((a, b) => b.versionNo - a.versionNo),
    hasHistory: (state) => (state.trace?.versions?.length ?? 0) > 1,
    currentVersion: (state) => state.trace?.versions?.[0]?.versionNo ?? null
  },
  actions: {
    async loadTrace(postingId: number): Promise<void> {
      this.loading = true
      this.error = null
      try {
        this.trace = await get<TraceResponse>(`/postings/${postingId}/trace`)
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '溯源信息加载失败'
      } finally {
        this.loading = false
      }
    }
  }
})
