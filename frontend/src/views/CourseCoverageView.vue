<script setup lang="ts">
import { onMounted } from 'vue'
import { storeToRefs } from 'pinia'
import { useRouter } from 'vue-router'
import { useCurriculumStore } from '../stores/curriculum'
import type { CoverageGapView } from '../types/api'

const store = useCurriculumStore()
const router = useRouter()
const { courses, courseId, coverage, loadingCourses, loadingCoverage, error } = storeToRefs(store)

onMounted(() => {
  void store.loadCourses()
})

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
        <span v-if="coverage" class="badge">已覆盖 {{ store.coveredCount }}</span>
        <span v-if="coverage" class="badge">涉及技能 {{ store.skillCount }}</span>
        <span v-if="coverage" class="badge badge-warn">缺口 {{ store.gapCount }}</span>
      </div>
    </div>

    <p v-if="error" class="error-state" role="alert">{{ error }}</p>
    <p v-else-if="loadingCoverage" class="muted">正在加载课程覆盖…</p>

    <div v-if="coverage" class="grid-2">
      <div class="card">
        <h2>已覆盖知识点</h2>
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
  </section>
</template>
