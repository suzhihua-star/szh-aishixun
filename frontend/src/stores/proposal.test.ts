import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import type { ProposalEvidence, ProposalProject, ProposalView } from '../types/api'

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>()
  return { ...actual, get: vi.fn(), post: vi.fn(), put: vi.fn() }
})

import { get, post, put } from '../api/client'
import { currentAcademicYear, useProposalStore } from './proposal'

const proposal: ProposalView = {
  id: 1,
  proposalNo: 'PROP-20251203-001',
  academicYear: '2025-2026',
  proposalType: 'ADD_COURSE',
  title: '增设《云原生实践》',
  content: '增加容器与编排实验',
  rationale: '岗位技能占比上升',
  evidenceStatus: 'SUFFICIENT',
  reviewStatus: 'DRAFT',
  versionNo: 1,
  createdAt: null
}

const evidence: ProposalEvidence[] = [
  { evidenceType: 'STAT', statSnapshotId: 7, forecastResultId: null, recordVersionId: null, note: '技能热度' },
  { evidenceType: 'DATA', statSnapshotId: null, forecastResultId: null, recordVersionId: 3, note: '缺口来源' }
]

const projects: ProposalProject[] = [
  {
    id: 11,
    itemName: '订单服务幂等改造',
    description: '去重键与唯一索引',
    deliverable: '代码与报告',
    dueDate: '2026-12-31',
    ownerId: 9,
    status: 'PLANNED',
    sortNo: 1
  }
]

describe('proposal store（AC-18）', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.mocked(get).mockReset()
    vi.mocked(post).mockReset()
    vi.mocked(put).mockReset()
  })

  it('按学年加载建议列表', async () => {
    vi.mocked(get).mockResolvedValueOnce([proposal])
    const store = useProposalStore()

    await store.load('2025-2026')

    expect(get).toHaveBeenCalledWith('/proposals', { academicYear: '2025-2026' })
    expect(store.items).toHaveLength(1)
    expect(store.loading).toBe(false)
  })

  it('详情同时拉取建议、依据链与配套项目', async () => {
    vi.mocked(get)
      .mockResolvedValueOnce(proposal)
      .mockResolvedValueOnce(evidence)
      .mockResolvedValueOnce(projects)
    const store = useProposalStore()

    await store.loadDetail(1)

    expect(get).toHaveBeenNthCalledWith(1, '/proposals/1')
    expect(get).toHaveBeenNthCalledWith(2, '/proposals/1/evidence')
    expect(get).toHaveBeenNthCalledWith(3, '/proposals/1/projects')
    expect(store.evidenceCount).toBe(2)
    expect(store.projects[0].itemName).toBe('订单服务幂等改造')
    expect(store.actionable).toBe(true)
  })

  it('评审提交 decision 与意见后刷新详情', async () => {
    vi.mocked(post).mockResolvedValueOnce(null)
    vi.mocked(get)
      .mockResolvedValueOnce({ ...proposal, reviewStatus: 'APPROVED' })
      .mockResolvedValueOnce([])
      .mockResolvedValueOnce([])
    const store = useProposalStore()

    await store.review(1, 'APPROVE', '同意')

    expect(post).toHaveBeenCalledWith('/proposals/1/review', { decision: 'APPROVE', comment: '同意' })
    expect(store.current?.reviewStatus).toBe('APPROVED')
    expect(store.notice).toContain('评审')
  })

  it('保存配套项目后刷新详情', async () => {
    vi.mocked(put).mockResolvedValueOnce(null)
    vi.mocked(get)
      .mockResolvedValueOnce(proposal)
      .mockResolvedValueOnce(evidence)
      .mockResolvedValueOnce([{ ...projects[0], status: 'IN_PROGRESS' }])
    const store = useProposalStore()

    await store.updateProject(1, 11, {
      itemName: '订单服务幂等改造',
      description: '去重键与唯一索引',
      deliverable: '代码与报告',
      ownerId: 9,
      dueDate: '2026-12-31',
      status: 'IN_PROGRESS'
    })

    expect(put).toHaveBeenCalledWith('/proposals/1/projects/11', expect.objectContaining({ status: 'IN_PROGRESS' }))
    expect(store.projects[0].status).toBe('IN_PROGRESS')
    expect(store.notice).toContain('配套项目')
  })

  it('学年按 9 月切分', () => {
    expect(currentAcademicYear(new Date('2025-08-31T10:00:00'))).toBe('2024-2025')
    expect(currentAcademicYear(new Date('2025-09-01T10:00:00'))).toBe('2025-2026')
  })
})
