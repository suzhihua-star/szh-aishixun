import { defineStore } from 'pinia'
import { ApiError, get } from '../api/client'
import type { PostingSummary, TraceResponse } from '../types/api'

interface MasterDataState {
  postings: PostingSummary[]
  keyword: string
  listLoading: boolean
  listError: string | null
  trace: TraceResponse | null
  loading: boolean
  error: string | null
}

/** 主数据 Store：先浏览招聘需求，再查看单条溯源与版本链（AC-05 / AC-06）。 */
export const useMasterDataStore = defineStore('masterdata', {
  state: (): MasterDataState => ({
    postings: [],
    keyword: '',
    listLoading: false,
    listError: null,
    trace: null,
    loading: false,
    error: null
  }),
  getters: {
    /** 版本号从新到旧，供时间线组件直接渲染。 */
    versions: (state) =>
      [...(state.trace?.versions ?? [])].sort((a, b) => b.versionNo - a.versionNo),
    hasHistory: (state) => (state.trace?.versions?.length ?? 0) > 1,
    currentVersion: (state) => state.trace?.versions?.[0]?.versionNo ?? null
  },
  actions: {
    async loadPostings(keyword?: string): Promise<void> {
      if (keyword !== undefined) {
        this.keyword = keyword
      }
      this.listLoading = true
      this.listError = null
      try {
        const query = encodeURIComponent(this.keyword.trim())
        this.postings = await get<PostingSummary[]>(`/postings?keyword=${query}&limit=50`)
      } catch (err) {
        this.listError = err instanceof ApiError ? err.message : '主数据加载失败'
      } finally {
        this.listLoading = false
      }
    },
    async loadTrace(postingId: number): Promise<void> {
      this.loading = true
      this.error = null
      try {
        this.trace = await get<TraceResponse>(`/postings/${postingId}/trace`)
      } catch (err) {
        this.trace = null
        this.error = err instanceof ApiError ? err.message : '溯源信息加载失败'
      } finally {
        this.loading = false
      }
    }
  }
})
