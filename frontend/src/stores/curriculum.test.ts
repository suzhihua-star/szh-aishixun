import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import type { CaseResourceView, CourseCoverageResult, CourseView } from '../types/api'

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>()
  return {
    ...actual,
    get: vi.fn(),
    http: { ...actual.http, post: vi.fn() }
  }
})

import { get, http } from '../api/client'
import { useCurriculumStore } from './curriculum'

const courses: CourseView[] = [
  { id: 1, courseCode: 'SE101', courseName: '程序设计基础' },
  { id: 2, courseCode: 'SE201', courseName: '数据库原理' }
]

const coverage: CourseCoverageResult = {
  courseId: 1,
  courseName: '程序设计基础',
  covered: [{ kpId: 1, kpCode: 'KP-01', kpName: '变量与类型', coverageLevel: 'FULL', skillIds: [1] }],
  skillIds: [1, 2],
  gaps: [{ kpId: 5, kpCode: 'KP-05', kpName: '事务与锁', skillIds: [2] }]
}

const caseRow: CaseResourceView = {
  id: 9,
  resourceCode: 'CASE-001',
  title: '订单服务幂等',
  resourceType: 'CODE',
  versionNo: 1,
  status: 'ACTIVE',
  storagePath: 'ab/abc',
  fileHash: 'abc',
  fileSize: 1024,
  kpIds: [5]
}

describe('curriculum store（AC-17 / AC-19）', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.mocked(get).mockReset()
    vi.mocked(http.post).mockReset()
  })

  it('加载课程后自动选中第一门并拉取覆盖', async () => {
    vi.mocked(get).mockResolvedValueOnce(courses).mockResolvedValueOnce(coverage)
    const store = useCurriculumStore()

    await store.loadCourses()

    expect(get).toHaveBeenNthCalledWith(1, '/courses')
    expect(get).toHaveBeenNthCalledWith(2, '/courses/1/coverage')
    expect(store.courseId).toBe(1)
    expect(store.coverage?.gaps).toHaveLength(1)
    expect(store.gapCount).toBe(1)
  })

  it('覆盖加载失败时保留空状态并给出可读错误', async () => {
    vi.mocked(get).mockRejectedValueOnce(new Error('boom'))
    const store = useCurriculumStore()

    await store.loadCoverage(3)

    expect(store.coverage).toBeNull()
    expect(store.error).toBe('课程覆盖加载失败')
    expect(store.loadingCoverage).toBe(false)
  })

  it('案例检索把知识点作为查询参数', async () => {
    vi.mocked(get).mockResolvedValueOnce([caseRow])
    const store = useCurriculumStore()

    await store.searchCases({ kpId: 5 })

    expect(get).toHaveBeenCalledWith('/cases', { kpId: 5 })
    expect(store.cases).toHaveLength(1)
    expect(store.cases[0].versionNo).toBe(1)
  })

  it('上传案例走 multipart 并返回新建资源', async () => {
    vi.mocked(http.post).mockResolvedValueOnce({ data: { code: 0, message: 'ok', traceId: 't', data: caseRow } })
    const store = useCurriculumStore()
    const file = new File(['demo'], 'case.txt', { type: 'text/plain' })

    const created = await store.uploadCase({ file, resourceCode: 'CASE-001', title: '订单服务幂等', kpIds: [5] })

    expect(created?.id).toBe(9)
    expect(http.post).toHaveBeenCalledTimes(1)
    const [path, form] = vi.mocked(http.post).mock.calls[0]
    expect(path).toBe('/cases')
    expect(form).toBeInstanceOf(FormData)
    expect((form as FormData).get('resourceCode')).toBe('CASE-001')
    expect(store.notice).toContain('案例已上传')
  })
})
