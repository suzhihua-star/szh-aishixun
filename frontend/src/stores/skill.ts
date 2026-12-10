import { defineStore } from 'pinia'
import { ApiError, get, post } from '../api/client'
import type { PendingResultView, SkillView } from '../types/api'

interface SkillState {
  skills: SkillView[]
  pending: PendingResultView[]
  loading: boolean
  saving: boolean
  error: string | null
}

/**
 * 技能复核 Store（AC-07、AC-08、AC-10、AC-11）。
 *
 * <p>「分级」判定在服务端：KEY 字段未经人工复核不得进入统计，页面只负责呈现与
 * 发起复核。这里不做任何本地放行逻辑，避免前端绕过 INV-04。
 */
export const useSkillStore = defineStore('skill', {
  state: (): SkillState => ({
    skills: [],
    pending: [],
    loading: false,
    saving: false,
    error: null
  }),
  getters: {
    keyPending: (state) => state.pending.filter((item) => item.fieldRisk === 'KEY'),
    activeSkills: (state) => state.skills.filter((item) => item.status === 'ACTIVE'),
    pendingCount: (state) => state.pending.length
  },
  actions: {
    async fetchSkills(status?: string, keyword?: string): Promise<void> {
      this.error = null
      const params = new URLSearchParams()
      if (status) {
        params.set('status', status)
      }
      if (keyword) {
        params.set('keyword', keyword)
      }
      const suffix = params.toString() ? `?${params.toString()}` : ''
      try {
        this.skills = (await get<SkillView[]>(`/skills${suffix}`)) ?? []
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '技能列表加载失败'
      }
    },
    async fetchPending(limit = 50): Promise<void> {
      this.loading = true
      this.error = null
      try {
        this.pending = (await get<PendingResultView[]>(`/extract/results?status=PENDING&limit=${limit}`)) ?? []
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '待复核结果加载失败'
      } finally {
        this.loading = false
      }
    },
    async decideResult(id: number, approve: boolean, note?: string): Promise<boolean> {
      this.error = null
      try {
        if (approve) {
          await post<void>(`/extract/results/${id}/approve`, {})
        } else {
          await post<void>(`/extract/results/${id}/reject`, { note: note ?? '人工驳回' })
        }
        this.pending = this.pending.filter((item) => item.id !== id)
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '复核操作失败'
        return false
      }
    },
    async rename(id: number, newName: string): Promise<boolean> {
      return this.runChange(async () => {
        await post(`/skills/${id}/rename`, { newName })
      })
    },
    async merge(sourceId: number, targetId: number): Promise<boolean> {
      return this.runChange(async () => {
        await post('/skills/merge', { sourceId, targetId })
      })
    },
    async addAlias(id: number, aliasName: string, aliasType = 'SYNONYM'): Promise<boolean> {
      return this.runChange(async () => {
        await post(`/skills/${id}/aliases`, { aliasName, aliasType })
      })
    },
    async runExtract(limit: number, onProgress?: (done: number, total: number) => void): Promise<Record<string, unknown> | null> {
      this.saving = true
      this.error = null
      try {
        // 入队成功即可返回：抽取在服务端后台执行，页面轮询任务进度，避免 20 个岗位跑一两分钟撞上请求超时。
        const started = await post<Record<string, unknown>>(`/extract/run?limit=${limit}`, {})
        const taskId = Number(started.taskId)
        for (let i = 0; i < 200; i += 1) {
          const status = await get<Record<string, unknown>>(`/extract/tasks/${taskId}`)
          onProgress?.(Number(status.processed ?? 0), Number(status.requested ?? 0))
          if (status.status === 'SUCCEEDED' || status.status === 'FAILED') {
            await this.fetchPending()
            return status
          }
          await new Promise((resolve) => setTimeout(resolve, 1500))
        }
        this.error = 'AI 抽取超时：任务仍在后台执行，稍后刷新待复核列表'
        return null
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : 'AI 抽取失败'
        return null
      } finally {
        this.saving = false
      }
    },
    async runChange(action: () => Promise<void>): Promise<boolean> {
      this.saving = true
      this.error = null
      try {
        await action()
        await this.fetchSkills()
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '操作失败'
        return false
      } finally {
        this.saving = false
      }
    }
  }
})
