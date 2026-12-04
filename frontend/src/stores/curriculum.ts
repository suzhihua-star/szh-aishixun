import { defineStore } from 'pinia'
import { ApiError, get, http, type ApiEnvelope } from '../api/client'
import type {
  CaseResourceView,
  CourseCoverageResult,
  CourseView
} from '../types/api'

interface CurriculumState {
  courses: CourseView[]
  courseId: number | null
  coverage: CourseCoverageResult | null
  cases: CaseResourceView[]
  kpFilter: number | null
  keyword: string
  loadingCourses: boolean
  loadingCoverage: boolean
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
    kpFilter: null,
    keyword: '',
    loadingCourses: false,
    loadingCoverage: false,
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
