<template>
  <main class="page">
    <header class="page-header">
      <h1>主数据</h1>
      <p class="subtitle">先浏览招聘需求，再查看单条记录的来源、批次与版本链（AC-05 / AC-06）。</p>
    </header>

    <div class="card">
      <div class="toolbar" style="margin: 0">
        <input
          v-model="keyword"
          class="input"
          type="search"
          placeholder="按企业或岗位名称筛选"
          aria-label="搜索企业或岗位"
          @keyup.enter="search"
        />
        <button class="button" type="button" :disabled="store.listLoading" @click="search">
          {{ store.listLoading ? '查询中…' : '查询' }}
        </button>
        <span class="muted">显示 {{ store.postings.length }} 条（上限 50 条）</span>
      </div>

      <ErrorState
        v-if="store.listError"
        class="compact"
        :title="store.listError"
        retry-label="重新加载列表"
        @retry="store.loadPostings()"
      />

      <table v-if="store.postings.length" class="table" style="margin-top: 14px">
        <thead>
          <tr>
            <th style="width: 64px">ID</th>
            <th>企业</th>
            <th>岗位</th>
            <th>区域</th>
            <th>发布日期</th>
            <th>来源</th>
            <th>批次</th>
            <th style="width: 72px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="row in store.postings"
            :key="row.id"
            :class="{ 'row-active': store.trace?.postingId === row.id }"
          >
            <td>{{ row.id }}</td>
            <td>{{ row.enterpriseName }}</td>
            <td>{{ row.jobName }}</td>
            <td>{{ row.city }}</td>
            <td>{{ row.publishDate || '—' }}</td>
            <td>{{ row.sourceCode }}</td>
            <td>{{ row.batchNo || '—' }}</td>
            <td>
              <button
                class="link"
                type="button"
                :disabled="store.loading"
                @click="open(row.id)"
              >
                {{ store.loading && postingId === row.id ? '加载中…' : '查看' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>

      <p v-else-if="!store.listLoading" class="muted" style="margin: 14px 0 0">
        暂无匹配的招聘需求。可先到「导入管理」上传数据，或换个关键字。
      </p>
    </div>

    <div class="card">
      <div class="section-head">
        <h2>按 ID 查询</h2>
        <span class="muted">已知招聘需求 ID 时可直接定位</span>
      </div>
      <form class="form-inline" @submit.prevent="load">
        <label>招聘需求 ID</label>
        <input v-model.number="postingId" class="input" type="number" min="1" required />
        <button class="button" type="submit" :disabled="store.loading">
          {{ store.loading ? '加载中…' : '查询' }}
        </button>
      </form>
      <ErrorState
        v-if="store.error"
        class="compact"
        :title="store.error"
        retry-label="重新查询"
        @retry="load()"
      />
    </div>

    <div v-if="store.trace" ref="traceCard" class="card trace-card">
      <h3>招聘需求 #{{ store.trace.postingId }}</h3>
      <p><SourceBadge :code="store.trace.sourceCode" :name="store.trace.sourceName" /></p>
      <p>
        批次：{{ store.trace.batchNo || '—' }} ｜ 导入时间：{{ formatTs(store.trace.importedAt) }} ｜
        导入人 ID：{{ store.trace.importedBy ?? '—' }}
      </p>
      <p>
        薪资：{{ store.trace.salaryMin ?? '—' }} ~ {{ store.trace.salaryMax ?? '—' }} ｜
        发布日期：{{ store.trace.publishDate || '—' }}
      </p>
      <router-link :to="`/masterdata/${store.trace.postingId}`" class="link">查看版本详情</router-link>
    </div>
  </main>
</template>

<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue'
import ErrorState from '../components/ErrorState.vue'
import SourceBadge from '../components/SourceBadge.vue'
import { useMasterDataStore } from '../stores/masterdata'

const store = useMasterDataStore()
const keyword = ref('')
const postingId = ref<number>(1)
const traceCard = ref<HTMLElement | null>(null)

onMounted(() => {
  void store.loadPostings()
})

function search(): void {
  void store.loadPostings(keyword.value)
}

async function open(id: number): Promise<void> {
  postingId.value = id
  await store.loadTrace(id)
  await nextTick()
  if (store.trace) {
    traceCard.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }
}

function load(): void {
  void store.loadTrace(postingId.value)
}

/** 后端返回 ISO 时间（含毫秒），展示到秒即可。 */
function formatTs(value: string | null | undefined): string {
  if (!value) {
    return '—'
  }
  return value.replace('T', ' ').slice(0, 19)
}
</script>
