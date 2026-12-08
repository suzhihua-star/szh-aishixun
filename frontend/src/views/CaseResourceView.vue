<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { useRoute } from 'vue-router'
import { useCurriculumStore } from '../stores/curriculum'

const store = useCurriculumStore()
const route = useRoute()
const { courses, cases, kpFilter, searching, uploading, error, notice } = storeToRefs(store)

const fileInput = ref<HTMLInputElement | null>(null)
// 案例页的课程筛选独立于课程覆盖页：默认「全部课程」，避免首屏被默认课程过滤掉。
const caseCourse = ref<number | null>(null)
const resourceCode = ref('')
const title = ref('')
const kpIdsText = ref('')

onMounted(async () => {
  await store.loadCourses()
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

function parseKpIds(): number[] {
  return kpIdsText.value
    .split(/[,\s]+/)
    .map((item) => Number(item))
    .filter((item) => Number.isFinite(item) && item > 0)
}

async function submitUpload(): Promise<void> {
  const file = fileInput.value?.files?.[0]
  if (!file) {
    store.error = '请选择要上传的案例文件'
    return
  }
  if (!resourceCode.value.trim()) {
    store.error = '请填写案例编码'
    return
  }
  const created = await store.uploadCase({
    file,
    resourceCode: resourceCode.value.trim(),
    title: title.value.trim() || undefined,
    kpIds: parseKpIds()
  })
  if (created) {
    resourceCode.value = ''
    title.value = ''
    kpIdsText.value = ''
    if (fileInput.value) {
      fileInput.value.value = ''
    }
    await store.searchCases({ kpId: kpFilter.value ?? undefined })
  }
}

async function search(): Promise<void> {
  await store.searchCases({
    kpId: kpFilter.value ?? undefined,
    courseId: caseCourse.value ?? undefined
  })
}
</script>

<template>
  <section>
    <header class="page-head">
      <h1>案例资源</h1>
      <p>软件工程全环节案例按知识点检索；同一编码同样内容重复上传返回既有版本（AC-19 / INV-06）。</p>
    </header>

    <div class="card">
      <div class="toolbar">
        <label class="field-inline">
          知识点 ID
          <input v-model.number="kpFilter" type="number" min="1" placeholder="如 3" />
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
    </div>

    <p v-if="error" class="error-state" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>

    <div class="card">
      <h2>案例列表（{{ cases.length }}）</h2>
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
            <td class="mono">{{ item.kpIds.join(', ') || '—' }}</td>
          </tr>
        </tbody>
      </table>
      <p v-else class="empty">没有匹配的案例；可以换一个知识点，或先上传一个。</p>
    </div>

    <div class="card">
      <h2>上传案例</h2>
      <div class="form-grid">
        <label>
          案例编码
          <input v-model="resourceCode" placeholder="如 CASE-JAVA-001" />
        </label>
        <label>
          标题
          <input v-model="title" placeholder="如 订单服务的接口幂等改造" />
        </label>
        <label>
          关联知识点 ID
          <input v-model="kpIdsText" placeholder="逗号分隔，如 1,2" />
        </label>
        <label>
          文件（≤5MB）
          <input ref="fileInput" type="file" />
        </label>
      </div>
      <button class="button" type="button" :disabled="uploading" @click="submitUpload">
        {{ uploading ? '上传中…' : '上传' }}
      </button>
    </div>
  </section>
</template>
