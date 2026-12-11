<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { storeToRefs } from 'pinia'
import { useRouter } from 'vue-router'
import CourseCreateDialog from '../components/CourseCreateDialog.vue'
import CourseKpDialog from '../components/CourseKpDialog.vue'
import { useCurriculumStore } from '../stores/curriculum'
import type { CourseCreatePayload, CoverageGapView } from '../types/api'

const store = useCurriculumStore()
const router = useRouter()
const {
  courses,
  courseId,
  coverage,
  knowledgePoints,
  loadingCourses,
  loadingCoverage,
  loadingKnowledgePoints,
  creatingCourse,
  addingKps,
  error,
  notice
} = storeToRefs(store)
const showCreate = ref(false)
const showAddKp = ref(false)
const selectedCourse = computed(() => courses.value.find((course) => course.id === courseId.value) ?? null)
const availableKps = computed(() =>
  knowledgePoints.value.filter(
    (kp) => !coverage.value?.covered.some((item) => item.kpId === kp.id)
  )
)

onMounted(() => {
  void store.loadCourses()
})

function openCreate(): void {
  void store.loadKnowledgePoints()
  showCreate.value = true
}

async function onCreate(payload: CourseCreatePayload): Promise<void> {
  const created = await store.createCourse(payload)
  if (created) {
    showCreate.value = false
  }
}

function openAddKp(): void {
  // 先打开弹窗，再异步加载知识点：即使加载失败，点击也必须有可见反馈。
  showAddKp.value = true
  void store.loadKnowledgePoints()
}

async function onAddKps(kpIds: number[]): Promise<void> {
  if (!courseId.value) {
    return
  }
  const added = await store.addKnowledgePoints(courseId.value, kpIds)
  if (added) {
    showAddKp.value = false
  }
}

function onCourseChange(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if (value) {
    void store.loadCoverage(value)
  }
}

function openCases(gap: CoverageGapView): void {
  router.push({ path: '/cases', query: { kpId: String(gap.kpId) } })
}
</script>

<template>
  <section>
    <header class="page-head">
      <h1>课程覆盖</h1>
      <p>看一门课教到了哪些知识点、哪些被岗位技能需要却没有覆盖（AC-17）。缺口直接跳到案例资源。</p>
    </header>

    <div class="card">
      <div class="toolbar">
        <label class="field-inline">
          课程
          <select :value="courseId ?? ''" :disabled="loadingCourses" @change="onCourseChange">
            <option v-if="courses.length === 0" value="">暂无课程</option>
            <option v-for="course in courses" :key="course.id" :value="course.id">
              {{ course.courseCode }} · {{ course.courseName }}
            </option>
          </select>
        </label>
        <button class="button" type="button" @click="openCreate">增设课程</button>
        <span v-if="coverage" class="badge">已覆盖 {{ store.coveredCount }}</span>
        <span v-if="coverage" class="badge">涉及技能 {{ store.skillCount }}</span>
        <span v-if="coverage" class="badge badge-warn">缺口 {{ store.gapCount }}</span>
      </div>
      <p v-if="selectedCourse" class="muted course-meta">
        {{ selectedCourse.courseCode }} · {{ selectedCourse.courseName }}
        <span v-if="selectedCourse.credit !== null && selectedCourse.credit !== undefined">
          · {{ selectedCourse.credit }} 学分
        </span>
        <span v-if="selectedCourse.hours !== null && selectedCourse.hours !== undefined">
          · {{ selectedCourse.hours }} 学时
        </span>
        <span v-if="selectedCourse.description"> · {{ selectedCourse.description }}</span>
      </p>
    </div>

    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <p v-if="error" class="error-state" role="alert">{{ error }}</p>
    <p v-else-if="loadingCoverage" class="muted">正在加载课程覆盖…</p>

    <div v-if="coverage" class="grid-2">
      <div class="card">
        <div class="section-head">
          <h2>已覆盖知识点</h2>
          <button class="button button-ghost" type="button" :disabled="!coverage" @click="openAddKp">
            补充知识点
          </button>
        </div>
        <table v-if="coverage.covered.length" class="table">
          <thead>
            <tr>
              <th>编码</th>
              <th>知识点</th>
              <th>覆盖程度</th>
              <th>关联技能</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in coverage.covered" :key="item.kpId">
              <td class="mono">{{ item.kpCode }}</td>
              <td>{{ item.kpName }}</td>
              <td><span class="badge">{{ item.coverageLevel }}</span></td>
              <td>{{ item.skillIds.length }}</td>
            </tr>
          </tbody>
        </table>
        <p v-else class="empty">这门课还没有登记知识点。</p>
      </div>

      <div class="card">
        <h2>缺口</h2>
        <p v-if="!coverage.gaps.length" class="empty">没有缺口：被技能需要的知识点都已覆盖。</p>
        <ul v-else class="gap-list">
          <li v-for="gap in coverage.gaps" :key="gap.kpId">
            <div>
              <strong>{{ gap.kpName }}</strong>
              <span class="mono muted"> · {{ gap.kpCode }}</span>
              <p class="muted">被 {{ gap.skillIds.length }} 个技能需要，本课程未覆盖。</p>
            </div>
            <button class="button button-ghost" type="button" @click="openCases(gap)">查看案例</button>
          </li>
        </ul>
      </div>
    </div>

    <CourseCreateDialog
      :open="showCreate"
      :knowledge-points="knowledgePoints"
      :submitting="creatingCourse"
      @close="showCreate = false"
      @submit="onCreate"
    />

    <CourseKpDialog
      :open="showAddKp"
      :course-name="selectedCourse ? `${selectedCourse.courseCode} · ${selectedCourse.courseName}` : ''"
      :options="availableKps"
      :submitting="addingKps"
      :loading="loadingKnowledgePoints"
      @close="showAddKp = false"
      @submit="onAddKps"
    />
  </section>
</template>

<style scoped>
/* .card label 的全局样式是 block + margin-bottom，会把工具条撑成两行；这里恢复单行对齐。 */
.toolbar .field-inline {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 0;
  white-space: nowrap;
}

.toolbar .field-inline select {
  width: auto;
  min-width: 260px;
  margin-top: 0;
}

.toolbar > .button {
  align-self: center;
}

.course-meta {
  margin: 8px 0 0;
}

@media (max-width: 720px) {
  .toolbar .field-inline {
    width: 100%;
  }

  .toolbar .field-inline select {
    flex: 1;
    min-width: 0;
  }
}
</style>
