<template>
  <section>
    <PageHeader
      title="热度与关联分析"
      description="按区域与时间窗口生成统计快照；排序结果中的每个数值都可回溯到参与计算的数据批次（AC-12）。"
    />

    <div class="workbench">
      <aside class="workbench-rail">
        <form class="rail-card stack-form" @submit.prevent="submit">
          <h3>生成快照</h3>
          <label>指标
            <select v-model="form.metricCode">
              <option v-for="metric in METRICS" :key="metric.code" :value="metric.code">{{ metric.label }}</option>
            </select>
          </label>
          <RegionSelect v-model:province="form.province" v-model:city="form.city" :allow-all="false" />
          <label>窗口开始<input v-model="form.windowStart" type="date" /></label>
          <label>窗口结束<input v-model="form.windowEnd" type="date" /></label>
          <p class="note">窗口留空时按该区域招聘数据的实际发布日期范围生成；窗口内没有可统计的数据会直接提示。</p>
          <button class="button" :disabled="store.loading">生成快照</button>
        </form>

        <div class="rail-card">
          <div class="section-head">
            <h3>历史快照</h3>
            <button class="link" type="button" :disabled="store.loading" @click="refreshSnapshots">刷新</button>
          </div>
          <select v-model.number="snapshotId" aria-label="选择快照">
            <option :value="0" disabled>选择快照 ID</option>
            <option v-for="item in store.snapshots" :key="item.id" :value="item.id">
              #{{ item.id }} · {{ metricLabel(item.metricCode) }} · {{ item.province }} / {{ item.city }} · {{ item.status }}
            </option>
          </select>
          <button class="button ghost" type="button" :disabled="store.loading || !snapshotId" @click="loadSelected">加载</button>

          <div v-if="store.snapshots.length" class="snapshot-list">
            <div
              v-for="item in store.snapshots"
              :key="item.id"
              class="snapshot-item"
              :class="{ active: item.id === snapshotId }"
            >
              <button class="snapshot-select" type="button" @click="selectSnapshot(item.id)">
                <strong>#{{ item.id }} · {{ metricLabel(item.metricCode) }}</strong>
                <small>{{ item.province || '-' }} / {{ item.city || '-' }} · {{ item.status }} · {{ item.valueCount }} 值</small>
              </button>
              <button
                class="snapshot-delete"
                type="button"
                :disabled="store.loading"
                :aria-label="`删除快照 #${item.id}`"
                @click="removeSnapshot(item)"
              >
                删除
              </button>
            </div>
          </div>
          <p v-else class="note">还没有已生成的快照。</p>
          <p class="note">快照 ID 由系统分配；删除是逻辑删除，历史结果仍保留用于审计。</p>
        </div>
      </aside>

      <div class="workbench-main">
        <p v-if="store.error" class="error">{{ store.error }}</p>
        <p v-if="store.loading" class="muted">处理中…</p>

        <template v-if="store.snapshot">
          <div class="card">
            <div class="result-head">
              <div>
                <p class="note">快照 #{{ store.snapshot.id }} · {{ store.snapshot.snapshotNo }}</p>
                <h2>{{ metricLabel(store.snapshot.metricCode) }} · {{ regionLabel }}</h2>
                <p class="note">{{ store.scopeNote }}</p>
              </div>
              <span class="badge" :class="store.snapshot.status === 'READY' ? 'success' : 'warning'">
                {{ store.snapshot.status }}
              </span>
            </div>
            <div class="meta-grid">
              <div class="meta-item">
                <div class="meta-label">区域</div>
                <div class="meta-value">{{ regionLabel }}</div>
              </div>
              <div class="meta-item">
                <div class="meta-label">窗口</div>
                <div class="meta-value">{{ store.snapshot.windowStart || '不限' }} ~ {{ store.snapshot.windowEnd || '不限' }}</div>
              </div>
              <div class="meta-item">
                <div class="meta-label">统计值</div>
                <div class="meta-value">{{ store.snapshot.values.length }} 条</div>
              </div>
              <div class="meta-item">
                <div class="meta-label">隔离记录</div>
                <div class="meta-value">{{ store.snapshot.quarantinedCount ?? 0 }} 条</div>
              </div>
            </div>
            <p class="note">
              数值回溯：
              <template v-if="store.snapshot.sourceBatchIds.length === 0">本快照没有关联批次。</template>
              <template v-else>
                <router-link v-for="id in store.snapshot.sourceBatchIds" :key="id" :to="`/imports/${id}`" class="batch-link">批次 #{{ id }}</router-link>
              </template>
            </p>
          </div>

          <HeatMap v-if="!isPostingTrend" :rows="store.heatRows" :periods="store.periods" />

          <div class="card">
            <h3>{{ isPostingTrend ? '招聘需求趋势' : '趋势线' }}</h3>
            <template v-if="isPostingTrend">
              <p class="note">按发布月份统计 ACTIVE 招聘需求条数；不要求技能已复核，口径 CALIBER-1。</p>
              <TrendChart :points="store.postingTrend" label="招聘需求" />
            </template>
            <template v-else>
              <label v-if="store.heatRows.length > 0" class="form-inline">
                对象
                <select v-model="trendKey">
                  <option :value="TREND_ALL">{{ aggregateLabel }}</option>
                  <option v-for="row in store.heatRows" :key="row.key" :value="row.key">{{ row.label }}</option>
                </select>
              </label>
              <p v-else class="note">没有可用于趋势线的对象。</p>
              <p v-if="trendKey === TREND_ALL && store.heatRows.length > 0" class="note">
                当前快照里单个对象可能只覆盖 1 个周期；合计曲线展示整体需求变化，切换到具体对象可看单期明细。
              </p>
              <TrendChart v-if="store.heatRows.length > 0" :points="trendPoints" :label="trendLabel" />
            </template>
          </div>

          <AssociationGraph v-if="!isPostingTrend" :nodes="store.association.nodes" :edges="store.association.edges" />
        </template>
        <EmptyState
          v-else-if="!store.loading"
          title="还没有统计快照"
          description="在左侧选择区域与时间窗口生成一次统计，或加载历史快照查看结果。"
        />
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import HeatMap from '../components/HeatMap.vue'
import TrendChart from '../components/TrendChart.vue'
import AssociationGraph from '../components/AssociationGraph.vue'
import EmptyState from '../components/EmptyState.vue'
import PageHeader from '../components/PageHeader.vue'
import RegionSelect from '../components/RegionSelect.vue'
import { METRICS, TREND_ALL, useAnalysisStore } from '../stores/analysis'
import type { TrendPoint } from '../stores/analysis'
import type { StatSnapshotSummary } from '../types/api'

const store = useAnalysisStore()
const snapshotId = ref<number>(0)
const trendKey = ref<string>(TREND_ALL)
const form = reactive({ ...store.filters })

onMounted(() => {
  void refreshSnapshots()
})

/** 列表刷新后，若当前选择为空，默认选最新一个 READY 快照（没有则选第一行）。 */
function syncSelectedSnapshot(): void {
  if (snapshotId.value !== 0) {
    return
  }
  const preferred = store.snapshots.find((item) => item.status === 'READY') ?? store.snapshots[0]
  if (preferred) {
    snapshotId.value = preferred.id
  }
}

async function refreshSnapshots(): Promise<void> {
  await store.listSnapshots()
  syncSelectedSnapshot()
  // 首屏直接带出最近一个可用快照，避免右栏只剩一块空状态。
  if (!store.snapshot && snapshotId.value > 0) {
    await store.load(snapshotId.value)
  }
}

/** 快照变化后保留用户选择；选中的对象不存在时回退到“全部合计”。 */
watch(
  () => store.heatRows,
  (rows) => {
    if (rows.length > 0 && trendKey.value !== TREND_ALL && !rows.some((row) => row.key === trendKey.value)) {
      trendKey.value = TREND_ALL
    }
  },
  { immediate: true }
)

const aggregateLabel = computed(() =>
  store.snapshot?.metricCode === 'POSTING_TREND'
    ? '全部区域（合计）'
    : store.snapshot?.metricCode?.startsWith('SKILL')
      ? '全部技能（合计）'
      : '全部对象（合计）'
)
const trendPoints = computed<TrendPoint[]>(() =>
  trendKey.value === TREND_ALL ? store.totalTrend : store.trend(trendKey.value)
)
const trendLabel = computed(() =>
  trendKey.value === TREND_ALL
    ? aggregateLabel.value
    : store.heatRows.find((row) => row.key === trendKey.value)?.label ?? '对象'
)
const isPostingTrend = computed(() => store.snapshot?.metricCode === 'POSTING_TREND')
const regionLabel = computed(() => {
  const summary = store.snapshots.find((item) => item.id === store.snapshot?.id)
  if (!summary) {
    return '—'
  }
  return [summary.province, summary.city].filter(Boolean).join(' / ') || '—'
})

function metricLabel(code: string): string {
  return METRICS.find((metric) => metric.code === code)?.label ?? code
}

async function submit(): Promise<void> {
  Object.assign(store.filters, form)
  await store.build()
  if (store.snapshot) {
    snapshotId.value = store.snapshot.id
    await refreshSnapshots()
  }
}

function loadSelected(): void {
  if (snapshotId.value > 0) {
    void store.load(snapshotId.value)
  }
}

function selectSnapshot(id: number): void {
  snapshotId.value = id
  void store.load(id)
}

async function removeSnapshot(item: StatSnapshotSummary): Promise<void> {
  const confirmed = window.confirm(
    `删除快照 #${item.id}？删除后列表不再显示，但历史结果仍保留用于审计。`
  )
  if (!confirmed) {
    return
  }
  await store.deleteSnapshot(item.id)
  if (snapshotId.value === item.id) {
    snapshotId.value = 0
  }
  syncSelectedSnapshot()
}
</script>
