import { defineStore } from 'pinia'
import { useAuthStore } from './auth'
import { apiBaseUrl } from '../utils/env'
import { ApiError, TOKEN_STORAGE_KEY, get } from '../api/client'
import type { AuditEntry } from '../types/api'

interface AuditFilters {
  userId: string
  eventType: string
  result: string
  from: string
  to: string
}

function isoDaysAgo(days: number): string {
  const date = new Date(Date.now() - days * 24 * 3600 * 1000)
  return date.toISOString().slice(0, 10)
}

export const useAuditStore = defineStore('audit', {
  state: () => ({
    rows: [] as AuditEntry[],
    filters: {
      userId: '',
      eventType: '',
      result: '',
      from: isoDaysAgo(7),
      to: new Date().toISOString().slice(0, 10)
    } as AuditFilters,
    loading: false,
    exporting: false,
    exportedAt: '',
    exportedBy: '',
    error: ''
  }),
  actions: {
    async load(): Promise<void> {
      this.loading = true
      this.error = ''
      try {
        const query = new URLSearchParams({ limit: '100' })
        for (const [key, value] of Object.entries(this.filters)) {
          if (value !== '') {
            query.set(key, value)
          }
        }
        this.rows = await get<AuditEntry[]>(`/audit/logs?${query.toString()}`)
      } catch (error) {
        this.error = error instanceof ApiError ? error.message : '审计日志加载失败'
      } finally {
        this.loading = false
      }
    },
    /** 导出 CSV：必须带 token 直接请求，浏览器原生下载（导出本身写审计，AC-22）。 */
    async exportCsv(): Promise<boolean> {
      this.exporting = true
      this.error = ''
      try {
        const query = new URLSearchParams({ from: this.filters.from, to: this.filters.to })
        const response = await fetch(`${apiBaseUrl()}/audit/export?${query.toString()}`, {
          headers: { Authorization: `Bearer ${localStorage.getItem(TOKEN_STORAGE_KEY) ?? ''}` }
        })
        if (!response.ok) {
          throw new Error(`导出失败（HTTP ${response.status}）`)
        }
        const blob = await response.blob()
        const link = document.createElement('a')
        link.href = URL.createObjectURL(blob)
        link.download = `audit-${this.filters.from}-${this.filters.to}.csv`
        link.click()
        URL.revokeObjectURL(link.href)
        this.exportedAt = new Date().toLocaleString('zh-CN', { hour12: false })
        this.exportedBy = useAuthStore().user?.username ?? '当前账号'
        return true
      } catch (error) {
        this.error = error instanceof Error ? error.message : '导出失败'
        return false
      } finally {
        this.exporting = false
      }
    }
  }
})
