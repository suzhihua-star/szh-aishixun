import { defineStore } from 'pinia'
import { ApiError, del, get, http, type ApiEnvelope } from '../api/client'
import type {
  CaseResourceView,
  CourseCoverageResult,
  CourseCreatePayload,
  CourseView,
  CreateKnowledgePointPayload,
  KnowledgePointView,
  SkillView
} from '../types/api'

interface CurriculumState {
  courses: CourseView[]
  courseId: number | null
  coverage: CourseCoverageResult | null
  cases: CaseResourceView[]
  knowledgePoints: KnowledgePointView[]
  skills: SkillView[]
  kpFilter: number | null
  kpKeyword: string
  keyword: string
  loadingCourses: boolean
  loadingCoverage: boolean
  loadingKnowledgePoints: boolean
  loadingSkills: boolean
  creatingCourse: boolean
  creatingKp: boolean
  addingKps: boolean
  searching: boolean
  uploading: boolean
  error: string | null
  notice: string | null
}

/**
 * 课程覆盖与案例资源 Store（AC-17 / AC-19）。
 *
 * <p>课程覆盖回答「教了什么、还缺什么」，案例资源回答「这个知识点有没有可用的工程案例」；
 * 两者共用课程选择，缺口行可直接跳到对应案例。
 */
export const useCurriculumStore = defineStore('curriculum', {
  state: (): CurriculumState => ({
    courses: [],
    courseId: null,
    coverage: null,
    cases: [],
    knowledgePoints: [],
    skills: [],
    kpFilter: null,
    kpKeyword: '',
    keyword: '',
    loadingCourses: false,
    loadingCoverage: false,
    loadingKnowledgePoints: false,
    loadingSkills: false,
    creatingCourse: false,
    creatingKp: false,
    addingKps: false,
    searching: false,
    uploading: false,
    error: null,
    notice: null
  }),
  getters: {
    /** 当前课程的缺口数，用于页面顶部摘要。 */
    gapCount: (state) => state.coverage?.gaps.length ?? 0,
    coveredCount: (state) => state.coverage?.covered.length ?? 0,
    skillCount: (state) => state.coverage?.skillIds.length ?? 0
  },
  actions: {
    async loadCourses(): Promise<void> {
      this.loadingCourses = true
      this.error = null
      try {
        this.courses = await get<CourseView[]>('/courses')
        if (this.courseId === null && this.courses.length > 0) {
          await this.loadCoverage(this.courses[0].id)
        }
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '课程列表加载失败'
      } finally {
        this.loadingCourses = false
      }
    },
    async loadCoverage(courseId: number): Promise<void> {
      this.courseId = courseId
      this.loadingCoverage = true
      this.error = null
      try {
        this.coverage = await get<CourseCoverageResult>(`/courses/${courseId}/coverage`)
      } catch (err) {
        this.coverage = null
        this.error = err instanceof ApiError ? err.message : '课程覆盖加载失败'
      } finally {
        this.loadingCoverage = false
      }
    },
    async loadKnowledgePoints(keyword?: string): Promise<void> {
      if (keyword !== undefined) {
        this.kpKeyword = keyword
      }
      this.loadingKnowledgePoints = true
      try {
        const keyword = this.kpKeyword.trim()
        this.knowledgePoints = keyword
          ? await get<KnowledgePointView[]>('/knowledge-points', { keyword })
          : await get<KnowledgePointView[]>('/knowledge-points')
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '知识点加载失败'
      } finally {
        this.loadingKnowledgePoints = false
      }
    },
    /** 技能目录只读，用于新增知识点时建立「知识点 → 技能」关联。 */
    async loadSkills(): Promise<void> {
      this.loadingSkills = true
      try {
        this.skills = await get<SkillView[]>('/skills', { status: 'ACTIVE' })
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '技能目录加载失败'
      } finally {
        this.loadingSkills = false
      }
    },
    /**
     * 新增知识点（AC-29）。教师及以上角色可写；成功后按当前关键词刷新，
     * 让新条目立即可被课程增设/案例上传复用。
     */
    async createKnowledgePoint(payload: CreateKnowledgePointPayload): Promise<KnowledgePointView | null> {
      this.creatingKp = true
      this.error = null
      this.notice = null
      try {
        const response = await http.post<ApiEnvelope<KnowledgePointView>>('/knowledge-points', payload)
        const created = response.data.data
        this.notice = `知识点 ${created.kpCode} 已新增。`
        await this.loadKnowledgePoints()
        return created
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '知识点新增失败'
        return null
      } finally {
        this.creatingKp = false
      }
    },
    /** 建立「技能 ↔ 知识点」关联；有该关联的缺口才会出现在课程覆盖里（AC-17/AC-29）。 */
    async addSkillMapping(skillId: number, kpId: number): Promise<boolean> {
      this.error = null
      this.notice = null
      try {
        await http.post<ApiEnvelope<unknown>>('/mappings/skill-kp', { skillId, kpId, weight: 1 })
        this.notice = '已关联技能；课程覆盖缺口会随该关联出现。'
        await this.loadKnowledgePoints()
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '技能关联失败'
        return false
      }
    },
    async removeSkillMapping(skillId: number, kpId: number): Promise<boolean> {
      this.error = null
      this.notice = null
      try {
        await del<ApiEnvelope<unknown>>('/mappings/skill-kp', { skillId, kpId })
        this.notice = '已解除技能关联。'
        await this.loadKnowledgePoints()
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '解除关联失败'
        return false
      }
    },
    /**
     * 按弹窗勾选结果增量同步技能关联：只对新增/移除的边调接口，最后回读一次，
     * 避免逐条刷新造成列表闪烁。
     */
    async saveSkillMappings(kpId: number, selected: number[]): Promise<boolean> {
      this.error = null
      this.notice = null
      try {
        const kp = this.knowledgePoints.find((item) => item.id === kpId)
        const current = kp?.skillIds ?? []
        for (const skillId of selected) {
          if (!current.includes(skillId)) {
            await http.post<ApiEnvelope<unknown>>('/mappings/skill-kp', { skillId, kpId, weight: 1 })
          }
        }
        for (const skillId of current) {
          if (!selected.includes(skillId)) {
            await del<ApiEnvelope<unknown>>('/mappings/skill-kp', { skillId, kpId })
          }
        }
        this.notice = '技能关联已更新。'
        await this.loadKnowledgePoints()
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '技能关联更新失败'
        return false
      }
    },
    /**
     * 增设课程。成功后刷新课程列表并自动切换到新课程，让用户立刻看到覆盖/缺口。
     */
    async createCourse(payload: CourseCreatePayload): Promise<CourseView | null> {
      this.creatingCourse = true
      this.error = null
      this.notice = null
      try {
        const response = await http.post<ApiEnvelope<CourseView>>('/courses', payload)
        const created = response.data.data
        this.notice = `课程 ${created.courseCode} 已增设。`
        // 先指向新课程，避免 loadCourses 自动加载旧的第一门课。
        this.courseId = created.id
        await this.loadCourses()
        await this.loadCoverage(created.id)
        return created
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '课程增设失败'
        return null
      } finally {
        this.creatingCourse = false
      }
    },
    /**
     * 已有课程补充知识点；成功后用服务端覆盖结果刷新当前视图。
     */
    async addKnowledgePoints(courseId: number, kpIds: number[]): Promise<boolean> {
      this.addingKps = true
      this.error = null
      this.notice = null
      try {
        const response = await http.post<ApiEnvelope<CourseCoverageResult>>(
          `/courses/${courseId}/kps`,
          { kpIds }
        )
        this.coverage = response.data.data
        this.courseId = courseId
        this.notice = '知识点已补充。'
        return true
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '知识点补充失败'
        return false
      } finally {
        this.addingKps = false
      }
    },
    /** 按知识点或课程检索案例；都不传时返回最近上传的案例。 */
    async searchCases(options: { kpId?: number; courseId?: number } = {}): Promise<void> {
      this.searching = true
      this.error = null
      try {
        const params: Record<string, unknown> = {}
        if (options.kpId) {
          params.kpId = options.kpId
        }
        if (options.courseId) {
          params.courseId = options.courseId
        }
        this.cases = await get<CaseResourceView[]>('/cases', params)
      } catch (err) {
        this.cases = []
        this.error = err instanceof ApiError ? err.message : '案例检索失败'
      } finally {
        this.searching = false
      }
    },
    async uploadCase(payload: {
      file: File
      resourceCode: string
      title?: string
      kpIds?: number[]
    }): Promise<CaseResourceView | null> {
      this.uploading = true
      this.error = null
      this.notice = null
      try {
        const form = new FormData()
        form.append('file', payload.file)
        form.append('resourceCode', payload.resourceCode)
        if (payload.title) {
          form.append('title', payload.title)
        }
        for (const kpId of payload.kpIds ?? []) {
          form.append('kpIds', String(kpId))
        }
        const response = await http.post<ApiEnvelope<CaseResourceView>>('/cases', form)
        this.notice = '案例已上传；同内容重复上传会返回既有版本。'
        return response.data.data
      } catch (err) {
        this.error = err instanceof ApiError ? err.message : '案例上传失败'
        return null
      } finally {
        this.uploading = false
      }
    }
  }
})
