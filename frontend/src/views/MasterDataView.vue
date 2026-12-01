<template>
  <section>
    <h2>主数据</h2>
    <p class="muted">输入招聘需求 ID 查看溯源与版本链（AC-05 / AC-06）。</p>
    <form class="card" @submit.prevent="load">
      <label>招聘需求 ID<input v-model.number="postingId" type="number" min="1" required /></label>
      <button class="button">查询</button>
    </form>

    <p v-if="store.error" class="error">{{ store.error }}</p>
    <p v-if="store.loading" class="muted">加载中…</p>

    <div v-if="store.trace" class="card">
      <h3>招聘需求 #{{ store.trace.postingId }}</h3>
      <p><SourceBadge :code="store.trace.sourceCode" :name="store.trace.sourceName" /></p>
      <p>批次：{{ store.trace.batchNo || '—' }} ｜ 导入时间：{{ store.trace.importedAt || '—' }} ｜ 操作人：{{ store.trace.importedBy ?? '—' }}</p>
      <p>薪资：{{ store.trace.salaryMin ?? '—' }} ~ {{ store.trace.salaryMax ?? '—' }} ｜ 发布日期：{{ store.trace.publishDate || '—' }}</p>
      <router-link :to="`/masterdata/${store.trace.postingId}`" class="link">查看版本详情</router-link>
    </div>
  </section>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import SourceBadge from '../components/SourceBadge.vue'
import { useMasterDataStore } from '../stores/masterdata'

const store = useMasterDataStore()
const postingId = ref<number>(7)

function load(): void {
  store.loadTrace(postingId.value)
}
</script>
