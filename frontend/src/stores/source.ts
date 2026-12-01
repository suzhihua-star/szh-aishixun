import { defineStore } from 'pinia'
import { ApiError, get, post } from '../api/client'
import type { SourceView } from '../types/api'

interface SourceState {
  items: SourceView[]
  loading: boolean
  error: string | null
}

/** 数据来源 Store（AC-01 / AC-02 的前端侧）。 */
export const useSourceStore = defineStore('source', {
  state: (): SourceState => ({ items: [], loading: false, error: null }),
  actions: {
    async fetchAll(): Promise<void> {
      this.loading = true
      this.error = null
      try {
        this.items = (await get<SourceView[]>('/sources')) ?? []
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '来源列表加载失败'
      } finally {
        this.loading = false
      }
    },
    async create(payload: {
      code: string
      name: string
      type: string
      complianceNote?: string
    }): Promise<boolean> {
      this.error = null
      try {
        const created = await post<SourceView>('/sources', payload)
        this.items = [...this.items, created]
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '来源登记失败'
        return false
      }
    },
    async authorize(id: number, docRef: string): Promise<boolean> {
      this.error = null
      try {
        await post<SourceView>(`/sources/${id}/authorize`, { docRef })
        await this.fetchAll()
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '授权登记失败'
        return false
      }
    }
  }
})
