import { defineStore } from 'pinia'
import { ApiError, get, post, put } from '../api/client'
import type { ProposalEvidence, ProposalProject, ProposalView } from '../types/api'

interface ProposalState {
  year: string
  items: ProposalView[]
  current: ProposalView | null
  evidence: ProposalEvidence[]
  projects: ProposalProject[]
  loading: boolean
  loadingDetail: boolean
  submitting: boolean
  error: string | null
  notice: string | null
}

/**
 * 专业调整建议 Store（AC-18）。
 *
 * <p>列表按学年查看，详情同时拉依据链与配套项目；评审只改变状态，不修改依据。
 */
export const useProposalStore = defineStore('proposal', {
  state: (): ProposalState => ({
    year: currentAcademicYear(),
    items: [],
    current: null,
    evidence: [],
    projects: [],
    loading: false,
    loadingDetail: false,
    submitting: false,
    error: null,
    notice: null
  }),
  getters: {
    /** 草稿与已提交的建议可操作，已通过的只读。 */
    actionable: (state) => state.current?.reviewStatus === 'DRAFT' || state.current?.reviewStatus === 'SUBMITTED',
    evidenceCount: (state) => state.evidence.length
  },
  actions: {
    async load(year?: string): Promise<void> {
      if (year) {
        this.year = year
      }
      this.loading = true
      this.error = null
      try {
        this.items = await get<ProposalView[]>('/proposals', { academicYear: this.year })
      } catch (err) {
        this.items = []
        this.error = err instanceof ApiError ? err.message : '年度建议加载失败'
      } finally {
        this.loading = false
      }
    },
    async loadDetail(id: number): Promise<void> {
      this.loadingDetail = true
      this.error = null
      try {
        this.current = await get<ProposalView>(`/proposals/${id}`)
        const [evidence, projects] = await Promise.all([
          get<ProposalEvidence[]>(`/proposals/${id}/evidence`),
          get<ProposalProject[]>(`/proposals/${id}/projects`)
        ])
        this.evidence = evidence
        this.projects = projects
      } catch (err) {
        this.current = null
        this.evidence = []
        this.projects = []
        this.error = err instanceof ApiError ? err.message : '建议详情加载失败'
      } finally {
        this.loadingDetail = false
      }
    },
    /** 生成一学年建议；缺少 READY 快照或 PUBLISHED 预测时后端返回 409。 */
    async generate(): Promise<void> {
      this.submitting = true
      this.error = null
      this.notice = null
      try {
        this.items = await post<ProposalView[]>('/proposals/generate', { academicYear: this.year })
        this.notice = `已加载 ${this.items.length} 条建议（同一年度不会重复生成）。`
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '生成年度建议失败'
      } finally {
        this.submitting = false
      }
    },
    async updateProject(
      proposalId: number,
      projectId: number,
      payload: {
        itemName: string
        description: string | null
        deliverable: string | null
        ownerId: number | null
        dueDate: string | null
        status: string
      }
    ): Promise<void> {
      this.submitting = true
      this.error = null
      try {
        await put<void>(`/proposals/${proposalId}/projects/${projectId}`, payload)
        await this.loadDetail(proposalId)
        this.notice = '配套项目已保存。'
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '配套项目保存失败'
      } finally {
        this.submitting = false
      }
    },
    async submit(id: number): Promise<void> {
      this.submitting = true
      this.error = null
      try {
        await post<void>(`/proposals/${id}/submit`)
        await this.loadDetail(id)
        this.notice = '已提交评审。'
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '提交失败'
      } finally {
        this.submitting = false
      }
    },
    async review(id: number, decision: 'APPROVE' | 'REJECT' | 'OBSERVE', comment?: string): Promise<void> {
      this.submitting = true
      this.error = null
      try {
        await post<void>(`/proposals/${id}/review`, { decision, comment })
        await this.loadDetail(id)
        this.notice = '评审结论已记录。'
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '评审失败'
      } finally {
        this.submitting = false
      }
    }
  }
})

/** 当前学年：9 月之后算下一学年。 */
export function currentAcademicYear(now: Date = new Date()): string {
  const year = now.getMonth() >= 8 ? now.getFullYear() : now.getFullYear() - 1
  return `${year}-${year + 1}`
}
