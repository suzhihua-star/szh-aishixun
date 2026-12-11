<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { useRoute } from 'vue-router'
import CaseUploadDialog from '../components/CaseUploadDialog.vue'
import { useCurriculumStore } from '../stores/curriculum'

const store = useCurriculumStore()
const route = useRoute()
const {
  courses,
  cases,
  kpFilter,
  knowledgePoints,
  loadingKnowledgePoints,
  searching,
  uploading,
  error,
  notice
} = storeToRefs(store)

// 案例页的课程筛选独立于课程覆盖页：默认「全部课程」，避免首屏被默认课程过滤掉。
const caseCourse = ref<number | null>(null)
const showUpload = ref(false)

onMounted(async () => {
  await store.loadCourses()
  void store.loadKnowledgePoints()
  const queryKp = Number(route.query.kpId)
  if (queryKp) {
    kpFilter.value = queryKp
  }
  await store.searchCases({ kpId: kpFilter.value ?? undefined })
})

watch(
  () => route.query.kpId,
  (value) => {
    const parsed = Number(value)
    if (parsed) {
      kpFilter.value = parsed
      void store.searchCases({ kpId: parsed })
    }
  }
)

function openUpload(): void {
  // 与补充知识点一致：先让弹窗可见，再异步加载选项；加载失败也有反馈。
  store.error = null
  showUpload.value = true
  void store.loadKnowledgePoints()
}

async function onUpload(payload: {
  file: File
  resourceCode: string
  title?: string
  kpIds: number[]
}): Promise<void> {
  const created = await store.uploadCase(payload)
  if (created) {
    showUpload.value = false
    await store.searchCases({ kpId: kpFilter.value ?? undefined })
  }
}

async function search(): Promise<void> {
  await store.searchCases({
    kpId: kpFilter.value ?? undefined,
    courseId: caseCourse.value ?? undefined
  })
}

function kpLabel(kpId: number): string {
  const kp = knowledgePoints.value.find((item) => item.id === kpId)
  return kp ? kp.kpName : `#${kpId}`
}
</script>

<template>
  <section>
    <header class="page-head">
      <div class="page-head-copy">
        <p class="kicker">CASE LIBRARY</p>
        <h1>案例资源</h1>
        <p class="page-desc">软件工程全环节案例按知识点检索；同一编码同样内容重复上传返回既有版本（AC-19 / INV-06）。</p>
      </div>
      <div class="page-head-actions">
        <button class="button" type="button" @click="openUpload">上传案例</button>
      </div>
    </header>

    <p v-if="error" class="error-state" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>

    <div class="card">
      <div class="section-head">
        <h2>案例列表</h2>
        <span class="badge">{{ cases.length }} 个资源</span>
      </div>

      <div class="toolbar case-toolbar">
        <label class="field-inline">
          知识点
          <select v-model.number="kpFilter">
            <option :value="null">全部知识点</option>
            <option v-for="kp in knowledgePoints" :key="kp.id" :value="kp.id">
              {{ kp.kpCode }} · {{ kp.kpName }}
            </option>
          </select>
        </label>
        <label class="field-inline">
          课程
          <select v-model.number="caseCourse">
            <option :value="null">全部课程</option>
            <option v-for="course in courses" :key="course.id" :value="course.id">
              {{ course.courseCode }} · {{ course.courseName }}
            </option>
          </select>
        </label>
        <button class="button" type="button" :disabled="searching" @click="search">
          {{ searching ? '检索中…' : '检索' }}
        </button>
      </div>

      <table v-if="cases.length" class="table">
        <thead>
          <tr>
            <th>编码</th>
            <th>标题</th>
            <th>类型</th>
            <th>版本</th>
            <th>大小</th>
            <th>知识点</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in cases" :key="item.id">
            <td class="mono">{{ item.resourceCode }}</td>
            <td>{{ item.title || '未命名案例' }}</td>
            <td>{{ item.resourceType || '—' }}</td>
            <td>v{{ item.versionNo }}</td>
            <td>{{ Math.max(1, Math.round(item.fileSize / 1024)) }} KB</td>
            <td>{{ item.kpIds.map(kpLabel).join('、') || '—' }}</td>
          </tr>
        </tbody>
      </table>
      <p v-else class="empty">没有匹配的案例；可以换一个知识点，或先上传一个。</p>
    </div>

    <CaseUploadDialog
      :open="showUpload"
      :knowledge-points="knowledgePoints"
      :loading="loadingKnowledgePoints"
      :uploading="uploading"
      :error="error"
      @close="showUpload = false"
      @submit="onUpload"
    />
  </section>
</template>
