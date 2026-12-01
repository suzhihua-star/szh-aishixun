<template>
  <section>
    <h2>招聘需求 #{{ id }}</h2>
    <p v-if="store.error" class="error">{{ store.error }}</p>
    <p v-if="store.loading" class="muted">加载中…</p>

    <template v-if="store.trace">
      <div class="card">
        <p><SourceBadge :code="store.trace.sourceCode" :name="store.trace.sourceName" /></p>
        <p>批次：{{ store.trace.batchNo || '—' }}</p>
        <p>导入时间：{{ store.trace.importedAt || '—' }} ｜ 操作人：{{ store.trace.importedBy ?? '—' }}</p>
        <p>去重键：<code>{{ store.trace.dedupeKey }}</code></p>
      </div>
      <h3>版本链</h3>
      <VersionTimeline :versions="store.versions" />
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import SourceBadge from '../components/SourceBadge.vue'
import VersionTimeline from '../components/VersionTimeline.vue'
import { useMasterDataStore } from '../stores/masterdata'

const store = useMasterDataStore()
const route = useRoute()
const id = computed(() => Number(route.params.id))

onMounted(() => {
  if (Number.isFinite(id.value)) {
    store.loadTrace(id.value)
  }
})
</script>
