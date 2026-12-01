<template>
  <section>
    <h2>批次详情</h2>
    <p v-if="store.error" class="error">{{ store.error }}</p>
    <p v-if="store.state === 'loading'" class="muted">加载中…</p>
    <div v-else-if="store.batch" class="card">
      <p>批次号：{{ store.batch.batchNo }}</p>
      <p>来源：{{ store.batch.sourceId }}</p>
      <p>状态：{{ store.batch.status }}</p>
      <p>总行数：{{ store.batch.totalRows }} ｜ 成功：{{ store.batch.successRows }} ｜ 失败：{{ store.batch.failedRows }}</p>
      <router-link to="/imports" class="link">返回导入列表</router-link>
    </div>
  </section>
</template>

<script setup lang="ts">
import { onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { useImportStore } from '../stores/import'

const store = useImportStore()
const route = useRoute()

onMounted(() => {
  const id = Number(route.params.id)
  if (Number.isFinite(id)) {
    store.loadBatch(id)
  }
})
</script>
