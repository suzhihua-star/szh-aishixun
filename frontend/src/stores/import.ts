import { defineStore } from 'pinia'
import { ApiError, get, post } from '../api/client'
import type { BatchView, ImportRequest } from '../types/api'

export type ImportState = 'idle' | 'loading' | 'submitting' | 'success' | 'error'

interface ImportStoreState {
  state: ImportState
  batch: BatchView | null
  error: string | null
  /** 需要安全管理员复核时，提示用户走复核流程（3105）。 */
  needsReview: boolean
  history: BatchView[]
}

/** 导入 Store：把后端四类结果映射为可展示的状态（AC-01 / AC-02）。 */
export const useImportStore = defineStore('import', {
  state: (): ImportStoreState => ({
    state: 'idle',
    batch: null,
    error: null,
    needsReview: false,
    history: []
  }),
  actions: {
    reset(): void {
      this.state = 'idle'
      this.batch = null
      this.error = null
      this.needsReview = false
    },
    async submit(payload: ImportRequest): Promise<boolean> {
      this.state = 'submitting'
      this.error = null
      this.needsReview = false
      try {
        const batch = await post<BatchView>('/imports', payload)
        this.batch = batch
        this.state = 'success'
        this.history = [batch, ...this.history].slice(0, 20)
        return true
      } catch (err) {
        const apiError = err instanceof ApiError ? err : null
        this.error = apiError?.message ?? '导入失败，请稍后重试'
        this.needsReview = apiError?.code === 3105
        this.state = 'error'
        return false
      }
    },
    async loadBatch(id: number): Promise<void> {
      this.state = 'loading'
      this.error = null
      try {
        this.batch = await get<BatchView>(`/imports/${id}`)
        this.state = 'success'
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '批次加载失败'
        this.state = 'error'
      }
    },
    /** 导入页首屏的最近批次；失败只影响列表，不阻断上传。 */
    async loadHistory(): Promise<void> {
      try {
        this.history = await get<BatchView[]>('/imports?limit=10')
      } catch {
        this.history = []
      }
    }
  }
})
