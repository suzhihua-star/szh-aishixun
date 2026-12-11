import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import type {
  CaseResourceView,
  CourseCoverageResult,
  CourseView,
  KnowledgePointView,
  SkillView
} from '../types/api'

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>()
  return {
    ...actual,
    get: vi.fn(),
    del: vi.fn(),
    http: { ...actual.http, post: vi.fn() }
  }
})

import { del, get, http } from '../api/client'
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
    vi.mocked(del).mockReset()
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

  it('增设课程后刷新列表并自动切换到新课程', async () => {
    const created: CourseView = { id: 3, courseCode: 'SE301', courseName: '软件测试' }
    const createdCoverage: CourseCoverageResult = {
      courseId: 3,
      courseName: '软件测试',
      covered: [],
      skillIds: [],
      gaps: []
    }
    vi.mocked(http.post).mockResolvedValueOnce({
      data: { code: 0, message: 'ok', traceId: 't', data: created }
    })
    vi.mocked(get)
      .mockResolvedValueOnce([...courses, created])
      .mockResolvedValueOnce(createdCoverage)
    const store = useCurriculumStore()

    const result = await store.createCourse({
      courseCode: 'SE301',
      courseName: '软件测试',
      credit: 3,
      hours: 48,
      kpIds: [5]
    })

    expect(result?.courseCode).toBe('SE301')
    expect(http.post).toHaveBeenCalledWith('/courses', {
      courseCode: 'SE301',
      courseName: '软件测试',
      credit: 3,
      hours: 48,
      kpIds: [5]
    })
    expect(store.courseId).toBe(3)
    expect(store.coverage?.courseName).toBe('软件测试')
    expect(store.notice).toContain('SE301')
  })

  it('加载增设课程可选的知识点', async () => {
    vi.mocked(get).mockResolvedValueOnce([{ id: 5, kpCode: 'KP-05', kpName: '事务与锁' }])
    const store = useCurriculumStore()

    await store.loadKnowledgePoints()

    expect(get).toHaveBeenCalledWith('/knowledge-points')
    expect(store.knowledgePoints).toHaveLength(1)
    expect(store.knowledgePoints[0].kpCode).toBe('KP-05')
  })

  it('为已有课程补充知识点后刷新覆盖结果', async () => {
    const updated: CourseCoverageResult = {
      ...coverage,
      covered: [
        ...coverage.covered,
        { kpId: 5, kpCode: 'KP-05', kpName: '事务与锁', coverageLevel: 'PARTIAL', skillIds: [2] }
      ],
      skillIds: [1, 2],
      gaps: []
    }
    vi.mocked(http.post).mockResolvedValueOnce({
      data: { code: 0, message: 'ok', traceId: 't', data: updated }
    })
    const store = useCurriculumStore()

    const added = await store.addKnowledgePoints(1, [5])

    expect(added).toBe(true)
    expect(http.post).toHaveBeenCalledWith('/courses/1/kps', { kpIds: [5] })
    expect(store.coverage?.covered).toHaveLength(2)
    expect(store.coverage?.gaps).toHaveLength(0)
    expect(store.notice).toContain('知识点')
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

  it('新增知识点后回读列表并保留技能关联', async () => {
    const created: KnowledgePointView = {
      id: 8,
      kpCode: 'KP-REACT',
      kpName: 'React 状态管理',
      kpType: 'KNOWLEDGE',
      stage: 'CODING',
      difficulty: 'BASIC',
      status: 'ACTIVE',
      skillIds: [3]
    }
    vi.mocked(http.post).mockResolvedValueOnce({
      data: { code: 0, message: 'ok', traceId: 't', data: created }
    })
    vi.mocked(get).mockResolvedValueOnce([created])
    const store = useCurriculumStore()

    const result = await store.createKnowledgePoint({
      kpCode: 'KP-REACT',
      kpName: 'React 状态管理',
      kpType: 'KNOWLEDGE',
      stage: 'CODING',
      difficulty: 'BASIC',
      skillIds: [3]
    })

    expect(result?.id).toBe(8)
    expect(http.post).toHaveBeenCalledWith('/knowledge-points', {
      kpCode: 'KP-REACT',
      kpName: 'React 状态管理',
      kpType: 'KNOWLEDGE',
      stage: 'CODING',
      difficulty: 'BASIC',
      skillIds: [3]
    })
    expect(get).toHaveBeenCalledWith('/knowledge-points')
    expect(store.notice).toContain('KP-REACT')
    expect(store.creatingKp).toBe(false)
  })

  it('技能目录只取 ACTIVE 供关联选择', async () => {
    const skills: SkillView[] = [
      {
        id: 3,
        skillCode: 'SK-React',
        skillName: 'React',
        skillType: 'TECH',
        status: 'ACTIVE',
        mergedIntoId: null,
        versionNo: 1,
        aliasCount: 0
      }
    ]
    vi.mocked(get).mockResolvedValueOnce(skills)
    const store = useCurriculumStore()

    await store.loadSkills()

    expect(get).toHaveBeenCalledWith('/skills', { status: 'ACTIVE' })
    expect(store.skills).toHaveLength(1)
  })

  it('保存技能关联时只发送新增/移除的边并回读一次', async () => {
    const kp: KnowledgePointView = {
      id: 5,
      kpCode: 'KP-05',
      kpName: '事务与锁',
      status: 'ACTIVE',
      skillIds: [1, 2]
    }
    vi.mocked(http.post).mockResolvedValue({ data: { code: 0, message: 'ok', traceId: 't', data: {} } })
    vi.mocked(del).mockResolvedValue({ data: { code: 0, message: 'ok', traceId: 't', data: null } })
    vi.mocked(get).mockResolvedValueOnce([kp])
    const store = useCurriculumStore()
    store.knowledgePoints = [kp]

    const saved = await store.saveSkillMappings(5, [2, 3])

    expect(saved).toBe(true)
    expect(http.post).toHaveBeenCalledTimes(1)
    expect(http.post).toHaveBeenCalledWith('/mappings/skill-kp', { skillId: 3, kpId: 5, weight: 1 })
    expect(del).toHaveBeenCalledTimes(1)
    expect(del).toHaveBeenCalledWith('/mappings/skill-kp', { skillId: 1, kpId: 5 })
    expect(get).toHaveBeenCalledWith('/knowledge-points')
  })
})
