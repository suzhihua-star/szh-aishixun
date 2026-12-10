<template>
  <section>
    <h2>热度与关联分析</h2>
    <p class="muted">按区域与时间窗口生成统计快照；排序结果中的每个数值都可回溯到参与计算的数据批次（AC-12）。</p>

    <form class="card form-grid" @submit.prevent="submit">
      <label>指标
        <select v-model="form.metricCode">
          <option v-for="metric in METRICS" :key="metric.code" :value="metric.code">{{ metric.label }}</option>
        </select>
      </label>
      <label>省份<input v-model.trim="form.province" placeholder="江苏省" /></label>
      <label>城市<input v-model.trim="form.city" placeholder="南京" /></label>
      <label>窗口开始<input v-model="form.windowStart" type="date" /></label>
      <label>窗口结束<input v-model="form.windowEnd" type="date" /></label>
      <p class="note form-note">窗口留空时按该区域招聘数据的实际发布日期范围生成；窗口内没有可统计的技能要求会直接提示，不会产出空快照。</p>
      <div class="form-actions"><button class="button" :disabled="store.loading">生成快照</button></div>
    </form>

    <form class="card form-inline" @submit.prevent="loadById">
      <label>按快照 ID 加载<input v-model.number="snapshotId" type="number" min="1" required /></label>
      <button class="button" :disabled="store.loading">加载</button>
    </form>

    <p v-if="store.error" class="error">{{ store.error }}</p>
    <p v-if="store.loading" class="muted">处理中…</p>

    <template v-if="store.snapshot">
      <div class="card">
        <h3>口径说明</h3>
        <p>{{ store.scopeNote }}</p>
        <p class="note">
          数值回溯：
          <template v-if="store.snapshot.sourceBatchIds.length === 0">本快照没有关联批次。</template>
          <template v-else>
            <router-link v-for="id in store.snapshot.sourceBatchIds" :key="id" :to="`/imports/${id}`" class="batch-link">批次 #{{ id }}</router-link>
          </template>
        </p>
      </div>

      <HeatMap :rows="store.heatRows" :periods="store.periods" />

      <div class="card">
        <h3>趋势线</h3>
        <label v-if="store.heatRows.length > 0" class="form-inline">
          对象
          <select v-model="trendKey">
            <option v-for="row in store.heatRows" :key="row.key" :value="row.key">{{ row.label }}</option>
          </select>
        </label>
        <p v-else class="note">没有可用于趋势线的对象。</p>
        <TrendChart v-if="store.heatRows.length > 0" :points="store.trend(trendKey)" :label="trendLabel" />
      </div>

      <AssociationGraph :nodes="store.association.nodes" :edges="store.association.edges" />
    </template>
    <EmptyState
      v-else-if="!store.loading"
      title="还没有统计快照"
      description="在上方选择区域与时间窗口生成一次统计，或输入历史快照 ID 加载结果。"
    />
  </section>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import HeatMap from '../components/HeatMap.vue'
import TrendChart from '../components/TrendChart.vue'
import AssociationGraph from '../components/AssociationGraph.vue'
import EmptyState from '../components/EmptyState.vue'
import { METRICS, useAnalysisStore } from '../stores/analysis'

const store = useAnalysisStore()
const snapshotId = ref<number>(1)
const trendKey = ref<string>('')
const form = reactive({ ...store.filters })

/** 快照变化后把趋势线切到合计最高的对象，避免残留上一个快照的键。 */
watch(
  () => store.heatRows,
  (rows) => {
    if (rows.length > 0 && !rows.some((row) => row.key === trendKey.value)) {
      trendKey.value = rows[0].key
    }
  },
  { immediate: true }
)

const trendLabel = computed(() => store.heatRows.find((row) => row.key === trendKey.value)?.label ?? '对象')

function submit(): void {
  Object.assign(store.filters, form)
  void store.build()
}

function loadById(): void {
  void store.load(snapshotId.value)
}
</script>
