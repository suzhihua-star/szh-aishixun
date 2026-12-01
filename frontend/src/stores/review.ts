import { defineStore } from 'pinia'
import { ApiError, get, post } from '../api/client'
import type { ReviewView } from '../types/api'

interface ReviewState {
  items: ReviewView[]
  loading: boolean
  error: string | null
}

/** 复核 Store：覆盖导入与权限变更的二次确认（AC-25）。 */
export const useReviewStore = defineStore('review', {
  state: (): ReviewState => ({ items: [], loading: false, error: null }),
  getters: {
    pending: (state) => state.items.filter((item) => item.status === 'PENDING'),
    pendingCount: (state) => state.items.filter((item) => item.status === 'PENDING').length
  },
  actions: {
    async fetchAll(): Promise<void> {
      this.loading = true
      this.error = null
      try {
        this.items = (await get<ReviewView[]>('/reviews')) ?? []
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '待复核列表加载失败'
      } finally {
        this.loading = false
      }
    },
    async decide(id: number, approve: boolean, reason?: string): Promise<boolean> {
      this.error = null
      try {
        const updated = await post<ReviewView>(`/reviews/${id}/decide`, { approve, reason })
        this.items = this.items.map((item) => (item.id === id ? updated : item))
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '复核操作失败'
        return false
      }
    }
  }
})
