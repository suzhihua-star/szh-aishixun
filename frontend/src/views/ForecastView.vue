<template>
  <section>
    <PageHeader
      title="人才需求预测"
      description="一次训练区域、岗位、技能三个维度并批量预测人才需求：输出趋势、区间、排行与预警，并保留回测误差用于持续评估优化（REQ-07 / REQ-08 / REQ-09）。"
    />

    <div class="workbench">
      <aside class="workbench-rail">
        <div class="rail-card">
          <form class="stack-form" @submit.prevent="askConfirm">
            <label>每维预测对象数量
              <select v-model.number="form.topN">
                <option v-for="size in topNSizes" :key="size" :value="size">{{ size }} 个</option>
              </select>
            </label>
            <RegionSelect
              v-model:province="regionProvince"
              v-model:city="regionCity"
            />
            <p class="note">区域范围只作用于「区域需求」；岗位与技能维度始终按全国汇总。</p>
            <label>预测年限
              <select v-model.number="form.horizonYears">
                <option :value="1">1 年</option>
                <option :value="2">2 年</option>
              </select>
            </label>
            <label>预测模型
              <select v-model="modelKey">
                <option
                  v-for="model in store.models"
                  :key="model.id"
                  :value="model.modelCode + '/' + model.modelVersion"
                  :disabled="!model.available"
                >
                  {{ model.modelName }} · 样本≥{{ model.minSample }} 期
                </option>
              </select>
            </label>
            <label>预警阈值（%）
              <input v-model.number="thresholdPct" type="number" min="1" max="200" step="1" />
            </label>
            <label>数据截止<input v-model="form.dataCutoff" type="date" required /></label>
            <p v-if="selectedModel" class="note">
              {{ selectedModel.modelCode }}/{{ selectedModel.modelVersion }} · {{ selectedModel.algorithm }} · {{ selectedModel.note }}
              <span v-if="selectedModel.available === false" class="warning">当前不可用：{{ selectedModel.unavailableReason }}</span>
            </p>
            <p v-if="isMimo" class="note">
              MiMo 逐对象云端调用（单次 30 秒超时），每维最多 {{ mimoBatchMax }} 个对象；云端结果不写回测指标，也不生成预警。
            </p>
            <p class="note">候选池：{{ candidateHint }}</p>
            <button class="button" :disabled="running || !canPublish">发起三维批量预测</button>
          </form>
        </div>

        <div v-if="pending" class="rail-card confirm-box">
          <h3>确认发布</h3>
          <p>
            确认发布？为区域{{ regionScopeLabel ? `（${regionScopeLabel}）` : '' }}、岗位、技能各取前 {{ form.topN }} 个对象，
            预测 {{ form.horizonYears }} 年，模型 {{ selectedModel?.modelName || form.modelCode }}/{{ form.modelVersion }}，
            预警阈值 {{ thresholdPct }}%。
          </p>
          <p class="note">
            发布后会绑定模型版本与输入快照，可复算；低于 {{ localMinSample }} 期的对象只给趋势参考，不进入数值排行与预警（INV-03 / AC-14）。
          </p>
          <div class="form-actions">
            <button class="button" :disabled="running" @click="confirmPublish">确认发布</button>
            <button class="button ghost" @click="pending = false">取消</button>
          </div>
        </div>

        <div class="rail-card">
          <h3>历史快照</h3>
          <form class="stack-form" @submit.prevent="loadById">
            <label>选择已有快照
              <select v-model.number="snapshotId" :disabled="selectableSnapshots.length === 0" required>
                <option :value="0" disabled>
                  {{ selectableSnapshots.length === 0 ? '暂无已生成快照' : '请选择快照' }}
                </option>
                <option v-for="item in selectableSnapshots" :key="item.snapshotId" :value="item.snapshotId">
                  #{{ item.snapshotId }} · {{ item.snapshotNo }} · {{ item.status }}
                </option>
              </select>
            </label>
            <button class="button ghost" :disabled="store.loading || snapshotId === 0">加载</button>
          </form>
          <button class="button ghost manager-toggle" type="button" @click="openManager">管理快照</button>
        </div>
      </aside>

      <div class="workbench-main">
        <p v-if="store.error" class="error">{{ store.error }}</p>
        <p v-if="batchProgress" class="muted">{{ batchProgress }}</p>

        <div v-if="managerOpen" class="card manager-card">
          <div class="drawer-head">
            <div>
              <h2>快照管理</h2>
              <p class="note">可筛选、加备注、逻辑删除；删除不物理丢弃结果（INV-06），删除后结果置 INVALID、预警自动关闭。</p>
            </div>
            <button class="button ghost" type="button" @click="managerOpen = false">关闭</button>
          </div>
          <div class="filter-row">
            <label>维度
              <select v-model="manageFilters.entityType">
                <option value="">全部维度</option>
                <option value="REGION">区域</option>
                <option value="JOB">岗位</option>
                <option value="SKILL">技能</option>
              </select>
            </label>
            <label>状态
              <select v-model="manageFilters.status">
                <option value="">全部状态</option>
                <option value="BUILT">BUILT</option>
                <option value="DELETED">DELETED</option>
              </select>
            </label>
            <label>关键词
              <input v-model.trim="manageFilters.keyword" maxlength="40" placeholder="快照号或备注" />
            </label>
            <button class="button ghost" type="button" :disabled="manageLoading" @click="loadManager">
              {{ manageLoading ? '查询中…' : '查询' }}
            </button>
          </div>
          <p v-if="managerError" class="error">{{ managerError }}</p>
          <div class="table-scroll manage-scroll">
            <table class="rank-table manage-table">
              <thead>
                <tr>
                  <th>快照</th><th>备注</th><th>维度</th><th>模型</th><th>状态</th>
                  <th>创建时间</th><th>结果数</th><th>预警</th><th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in store.managedSnapshots" :key="item.snapshotId">
                  <td :title="item.snapshotNo">#{{ item.snapshotId }}</td>
                  <td>
                    <input
                      v-if="editingId === item.snapshotId"
                      v-model="editingLabel"
                      maxlength="120"
                      class="label-input"
                      placeholder="如：2027 春招基线"
                    />
                    <span v-else>{{ item.label || '—' }}</span>
                  </td>
                  <td>{{ dimensionLabel(item.entityType) }}</td>
                  <td>{{ item.modelVersion || '—' }}</td>
                  <td><span class="badge" :class="statusClass(item.status)">{{ item.status }}</span></td>
                  <td class="manage-time">{{ formatDate(item.createdAt) }}<br />{{ formatClock(item.createdAt) }}</td>
                  <td>{{ item.rowCount }}</td>
                  <td>{{ item.alertCount }}</td>
                  <td class="manage-actions">
                    <template v-if="editingId === item.snapshotId">
                      <button class="button ghost small" type="button" :disabled="manageLoading" @click="saveRename(item)">保存</button>
                      <button class="button ghost small" type="button" @click="editingId = 0">取消</button>
                    </template>
                    <template v-else-if="confirmDeleteId === item.snapshotId">
                      <button class="button danger small" type="button" :disabled="manageLoading" @click="doDelete(item)">确认删除</button>
                      <button class="button ghost small" type="button" @click="confirmDeleteId = 0">取消</button>
                    </template>
                    <template v-else>
                      <button class="button ghost small" type="button" :disabled="item.status === 'DELETED'" @click="startRename(item)">改名</button>
                      <button class="button ghost small" type="button" :disabled="item.status === 'DELETED'" @click="confirmDeleteId = item.snapshotId">删除</button>
                    </template>
                  </td>
                </tr>
                <tr v-if="store.managedSnapshots.length === 0">
                  <td colspan="9" class="muted">没有符合条件的快照</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>

        <template v-for="dim in dimensions" :key="dim.value">
          <div v-if="panels[dim.value]" class="card">
            <div class="result-head">
              <div>
                <p class="note">快照 #{{ panels[dim.value]!.snapshotId }} · {{ panels[dim.value]!.snapshotNo }}</p>
                <h2>{{ dim.label }} · {{ panels[dim.value]!.regionCode || '全国' }}</h2>
                <p class="note">
                  样本 {{ panels[dim.value]!.rowCount }} 期 ｜ 预测 {{ panels[dim.value]!.horizonYears }} 年 ｜
                  模型 {{ panels[dim.value]!.modelVersion || '—' }}
                </p>
              </div>
              <span class="badge" :class="panels[dim.value]!.status === 'PUBLISHED' ? 'success' : 'warning'">
                {{ panels[dim.value]!.status }}
              </span>
            </div>
            <p v-if="panels[dim.value]!.analysis" class="analysis">
              <strong>模型分析：</strong>{{ panels[dim.value]!.analysis }}
            </p>
            <div v-if="panels[dim.value]!.evaluation" class="kpi-grid">
              <div class="kpi">
                <span class="kpi-label">回测 WAPE</span>
                <strong>{{ formatPercent(panels[dim.value]!.evaluation!.mape) }}</strong>
                <span class="note">{{ panels[dim.value]!.evaluation!.evalMethod }} · 留出 {{ panels[dim.value]!.evaluation!.holdout }} 期</span>
              </div>
              <div class="kpi">
                <span class="kpi-label">MAE</span>
                <strong>{{ formatNumber(panels[dim.value]!.evaluation!.mae) }}</strong>
                <span class="note">平均绝对误差</span>
              </div>
              <div class="kpi">
                <span class="kpi-label">RMSE</span>
                <strong>{{ formatNumber(panels[dim.value]!.evaluation!.rmse) }}</strong>
                <span class="note">均方根误差</span>
              </div>
              <div class="kpi">
                <span class="kpi-label">预测对象</span>
                <strong>{{ (panels[dim.value]!.ranking ?? []).length }}</strong>
                <span class="note">样本不足 {{ insufficientCount(dim.value) }} 个</span>
              </div>
            </div>
            <p v-else-if="panels[dim.value]!.modelVersion?.startsWith('MIMO') || panels[dim.value]!.modelName?.startsWith('MiMo')" class="note">
              云端模型不写回测指标，结果只带方法说明与区间。
            </p>
            <p v-else class="note">
              共 {{ (panels[dim.value]!.ranking ?? []).length }} 个对象，样本均低于 {{ localMinSample }} 期，未生成回测指标。
            </p>
            <div class="toolbar">
              <button class="button ghost" :disabled="store.loading" @click="recalc(dim.value)">按快照复算</button>
              <router-link class="button ghost" to="/alerts">查看预警清单</router-link>
              <span v-if="dim.value === 'REGION' && publishedAlertCount > 0" class="badge">本次新增 {{ publishedAlertCount }} 条预警</span>
            </div>
          </div>

          <div v-if="(panels[dim.value]?.advice ?? []).length" class="card advice-card">
            <h3>给决策者的建议</h3>
            <div v-for="(item, idx) in panels[dim.value]!.advice" :key="idx" class="advice-item" :class="item.level">
              <p class="advice-title">{{ item.title }}</p>
              <p class="advice-content">{{ item.content }}</p>
              <p class="advice-basis">依据：{{ item.basis }}</p>
            </div>
          </div>

          <div v-if="panels[dim.value]" class="card">
            <h3>需求排行 · {{ dim.label }}</h3>
            <p class="note">按预测年值降序；增速 = 预测年值相对最近 12 个月年化值的变动。点击行查看趋势。</p>
            <p v-if="(panels[dim.value]!.ranking ?? []).length === 0" class="muted">本维度没有达到门槛的候选对象。</p>
            <div v-else class="table-scroll">
              <table class="table rank-table">
                <thead>
                  <tr>
                    <th>排名</th>
                    <th>对象</th>
                    <th>样本</th>
                    <th>最近月</th>
                    <th>最近值</th>
                    <th>预测年值</th>
                    <th>95% 区间</th>
                    <th>增速</th>
                    <th>状态</th>
                  </tr>
                </thead>
                <tbody>
                  <tr
                    v-for="row in panels[dim.value]!.ranking"
                    :key="`${row.entityType}-${row.entityId}-${row.regionCode}-${row.forecastYear}`"
                    :class="{ selected: isSelected(dim.value, row) }"
                    @click="selectRow(dim.value, row)"
                  >
                    <td>{{ row.rank }}</td>
                    <td>
                      <strong>{{ row.entityName || '—' }}</strong>
                      <span v-if="row.regionCode && row.entityType !== 'REGION'" class="note">· {{ row.regionCode }}</span>
                    </td>
                    <td>{{ row.observedPeriods }}</td>
                    <td>{{ row.lastPeriod || '—' }}</td>
                    <td>{{ formatNumber(row.lastValue) }}</td>
                    <td>{{ row.insufficientFlag ? '—' : formatNumber(row.forecastValue) }}</td>
                    <td>{{ intervalOf(row) }}</td>
                    <td :class="{ negative: !row.insufficientFlag && row.growthRate < 0 }">
                      {{ row.insufficientFlag ? '—' : formatPercent(row.growthRate) }}
                    </td>
                    <td>
                      <span v-if="row.insufficientFlag" class="tag tag-warn">趋势参考</span>
                      <span v-else class="tag">数值预测</span>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>

          <ForecastTrendChart
            v-if="panels[dim.value] && selectedRows[dim.value]"
            :history="panelSeries[dim.value]"
            :forecasts="selectedForecasts(dim.value)"
            :label="selectedLabel(dim.value)"
          />
        </template>

        <EmptyState
          v-if="!hasAnyPanel && !running"
          title="尚未加载预测快照"
          description="在左侧选择对象数量、区域范围与预测年限，发起三维批量预测；或加载已有快照。"
        />
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import ForecastTrendChart from '../components/ForecastTrendChart.vue'
import EmptyState from '../components/EmptyState.vue'
import PageHeader from '../components/PageHeader.vue'
import RegionSelect from '../components/RegionSelect.vue'
import { CITIES_BY_PROVINCE, PROVINCES } from '../data/regions'
import { useForecastStore } from '../stores/forecast'
import type {
  ForecastBatchRequest,
  ForecastRankingRow,
  ForecastSeriesPoint,
  ForecastSnapshotSummary,
  ForecastSnapshotView
} from '../types/api'

type Dimension = 'REGION' | 'JOB' | 'SKILL'

const dimensions: Array<{ value: Dimension; label: string }> = [
  { value: 'REGION', label: '区域需求' },
  { value: 'JOB', label: '岗位需求' },
  { value: 'SKILL', label: '技能需求' }
]
const localMinSample = 30
const mimoBatchMax = 5

const store = useForecastStore()
const snapshotId = ref<number>(0)
const pending = ref(false)
const running = ref(false)
const batchProgress = ref('')
const modelKey = ref('AUTO/v1')
const thresholdPct = ref(20)
const publishedAlertCount = ref(0)
const regionProvince = ref('')
const regionCity = ref('')
const syncingScope = ref(false)
const managerOpen = ref(false)
const managerError = ref('')
const manageLoading = ref(false)
const editingId = ref(0)
const editingLabel = ref('')
const confirmDeleteId = ref(0)
const manageFilters = reactive({ entityType: '', status: '', keyword: '' })
const selectableSnapshots = computed(() => store.snapshots.filter((item) => item.status !== 'DELETED'))

const panels = reactive<Record<Dimension, ForecastSnapshotView | null>>({
  REGION: null,
  JOB: null,
  SKILL: null
})
const panelSeries = reactive<Record<Dimension, ForecastSeriesPoint[]>>({
  REGION: [],
  JOB: [],
  SKILL: []
})
const selectedRows = reactive<Record<Dimension, ForecastRankingRow | null>>({
  REGION: null,
  JOB: null,
  SKILL: null
})

const form = reactive({
  horizonYears: 1,
  modelCode: 'AUTO',
  modelVersion: 'v1',
  topN: 8,
  alertThreshold: 0.2,
  dataCutoff: '2026-09-30',
  operatorId: 0
})

const isMimo = computed(() => form.modelCode === 'MIMO')
const topNSizes = computed(() => (isMimo.value ? [3, 5] : [5, 10, 20]))
const selectedModel = computed(() => store.models.find(
  (model) => `${model.modelCode}/${model.modelVersion}` === modelKey.value
))
const canPublish = computed(() => selectedModel.value?.available !== false)
const hasAnyPanel = computed(() => dimensions.some((dim) => panels[dim.value] !== null))
const regionScopeLabel = computed(() => regionCity.value || regionProvince.value || '全国')
const candidateHint = computed(() => {
  if (store.candidates.length === 0) {
    return '该范围内暂无 ≥12 期可训练数据'
  }
  return store.candidates
    .slice(0, 5)
    .map((item) => `${item.entityName}（${item.observedPeriods} 期）`)
    .join('、') + (store.candidates.length > 5 ? ' 等' : '')
})

function candidateFilters(): { province?: string; city?: string } {
  return { province: regionProvince.value || undefined, city: regionCity.value || undefined }
}

function provinceOfCity(city: string): string {
  for (const [province, cities] of Object.entries(CITIES_BY_PROVINCE)) {
    if (cities.includes(city)) {
      return province
    }
  }
  return ''
}

watch([regionProvince, regionCity], () => {
  if (syncingScope.value) {
    return
  }
  void store.loadCandidates('REGION', 30, candidateFilters())
})

watch(modelKey, (value) => {
  const [code, version] = value.split('/')
  form.modelCode = code
  form.modelVersion = version
  if (code === 'MIMO' && form.topN > mimoBatchMax) {
    form.topN = mimoBatchMax
  }
})

watch(thresholdPct, (value) => {
  form.alertThreshold = value / 100
})

async function loadManager(): Promise<void> {
  managerError.value = ''
  manageLoading.value = true
  try {
    await store.loadManagedSnapshots({
      entityType: manageFilters.entityType || undefined,
      status: manageFilters.status || undefined,
      keyword: manageFilters.keyword || undefined,
      limit: 200
    })
    if (store.error) {
      managerError.value = store.error
    }
  } finally {
    manageLoading.value = false
  }
}

function openManager(): void {
  managerOpen.value = true
  editingId.value = 0
  confirmDeleteId.value = 0
  void loadManager()
}

function startRename(item: ForecastSnapshotSummary): void {
  editingId.value = item.snapshotId
  editingLabel.value = item.label ?? ''
  confirmDeleteId.value = 0
}

async function saveRename(item: ForecastSnapshotSummary): Promise<void> {
  manageLoading.value = true
  managerError.value = ''
  const ok = await store.renameSnapshot(item.snapshotId, editingLabel.value.trim())
  manageLoading.value = false
  if (ok) {
    editingId.value = 0
  } else {
    managerError.value = store.error || '备注修改失败'
  }
}

async function doDelete(item: ForecastSnapshotSummary): Promise<void> {
  manageLoading.value = true
  managerError.value = ''
  const ok = await store.deleteSnapshot(item.snapshotId)
  manageLoading.value = false
  if (!ok) {
    managerError.value = store.error || '快照删除失败'
    return
  }
  confirmDeleteId.value = 0
  manageFilters.status = ''
  await loadManager()
  if (snapshotId.value === item.snapshotId) {
    snapshotId.value = 0
  }
  const dim = item.entityType as Dimension | null
  if (dim && panels[dim]?.snapshotId === item.snapshotId) {
    panels[dim] = null
    selectedRows[dim] = null
    panelSeries[dim] = []
  }
}

function dimensionLabel(entityType: string | null): string {
  if (entityType === 'REGION') return '区域'
  if (entityType === 'JOB') return '岗位'
  if (entityType === 'SKILL') return '技能'
  return '—'
}

function statusClass(status: string): string {
  if (status === 'DELETED') return 'danger'
  if (status === 'PUBLISHED') return 'success'
  return 'warning'
}

function formatDate(value: string | null): string {
  return value ? value.slice(0, 10) : '—'
}

function formatClock(value: string | null): string {
  return value && value.length >= 16 ? value.slice(11, 16) : ''
}

onMounted(async () => {
  await Promise.all([store.loadModels(), store.loadSnapshots(), store.loadCandidates('REGION', 30, candidateFilters())])
  if (!store.models.some((model) => `${model.modelCode}/${model.modelVersion}` === modelKey.value)) {
    const firstAvailable = store.models.find((model) => model.available)
    if (firstAvailable) {
      modelKey.value = `${firstAvailable.modelCode}/${firstAvailable.modelVersion}`
    }
  }
  if (snapshotId.value === 0 && selectableSnapshots.value.length > 0) {
    const preferred = selectableSnapshots.value.find((item) => item.status === 'PUBLISHED') ?? selectableSnapshots.value[0]
    snapshotId.value = preferred.snapshotId
    loadById()
  }
})

function askConfirm(): void {
  pending.value = true
}

async function confirmPublish(): Promise<void> {
  form.alertThreshold = thresholdPct.value / 100
  await store.loadAlerts('OPEN')
  const existingAlertIds = new Set(store.alerts.map((alert) => alert.id))
  running.value = true
  let lastView: ForecastSnapshotView | null = null
  for (const dim of dimensions) {
    batchProgress.value = `正在生成${dim.label}快照…`
    const request: ForecastBatchRequest = {
      entityType: dim.value,
      horizonYears: form.horizonYears as 1 | 2,
      modelCode: form.modelCode,
      modelVersion: form.modelVersion,
      topN: form.topN,
      alertThreshold: form.alertThreshold,
      dataCutoff: form.dataCutoff,
      operatorId: 0,
      province: dim.value === 'REGION' ? regionProvince.value || undefined : undefined,
      city: dim.value === 'REGION' ? regionCity.value || undefined : undefined
    }
    const view = await store.publishBatch(request)
    if (!view) {
      break
    }
    lastView = view
    panels[dim.value] = view
    selectedRows[dim.value] = null
    panelSeries[dim.value] = []
    const first = (view.ranking ?? [])[0]
    if (first) {
      await selectRow(dim.value, first)
    }
  }
  running.value = false
  batchProgress.value = ''
  if (lastView) {
    pending.value = false
    snapshotId.value = lastView.snapshotId
    await Promise.all([store.loadSnapshots(), store.loadAlerts('OPEN')])
    publishedAlertCount.value = store.alerts.filter((alert) => !existingAlertIds.has(alert.id)).length
  }
}

async function loadById(): Promise<void> {
  if (snapshotId.value <= 0) {
    return
  }
  const view = await store.load(snapshotId.value)
  if (!view) {
    return
  }
  const type = (view.entityType as Dimension) || 'REGION'
  panels[type] = view
  if (type === 'REGION') {
    syncingScope.value = true
    const scopeRegion = view.regionCode ?? ''
    if (!scopeRegion) {
      regionProvince.value = ''
      regionCity.value = ''
    } else if (PROVINCES.includes(scopeRegion)) {
      regionProvince.value = scopeRegion
      regionCity.value = ''
    } else {
      regionCity.value = scopeRegion
      regionProvince.value = provinceOfCity(scopeRegion)
    }
    void nextTick(() => {
      syncingScope.value = false
    })
  }
  await selectRow(type, (view.ranking ?? [])[0] ?? null)
}

function recalc(dim: Dimension): void {
  const panel = panels[dim]
  if (!panel) {
    return
  }
  void store.recalc(panel.snapshotId).then(async () => {
    if (store.snapshot) {
      panels[dim] = store.snapshot
      await selectRow(dim, (store.snapshot.ranking ?? [])[0] ?? null)
    }
  })
}

async function selectRow(dim: Dimension, row: ForecastRankingRow | null): Promise<void> {
  selectedRows[dim] = row
  const panel = panels[dim]
  if (!row || !panel) {
    panelSeries[dim] = []
    return
  }
  panelSeries[dim] = await store.fetchSeries(panel.snapshotId, row.entityType, row.entityId, row.regionCode)
}

function selectedForecasts(dim: Dimension): ForecastRankingRow[] {
  const row = selectedRows[dim]
  if (!row || !panels[dim]) {
    return []
  }
  return (panels[dim]!.ranking ?? []).filter(
    (item) => item.entityType === row.entityType
      && item.entityId === row.entityId
      && item.regionCode === row.regionCode
  )
}

function selectedLabel(dim: Dimension): string {
  const row = selectedRows[dim]
  if (!row) {
    return ''
  }
  return row.entityType === 'REGION' ? row.entityName : `${row.entityName}${row.regionCode ? ' · ' + row.regionCode : ''}`
}

function isSelected(dim: Dimension, row: ForecastRankingRow): boolean {
  const selected = selectedRows[dim]
  return selected?.entityType === row.entityType
    && selected?.entityId === row.entityId
    && selected?.regionCode === row.regionCode
}

function insufficientCount(dim: Dimension): number {
  return (panels[dim]?.ranking ?? []).filter((row) => row.insufficientFlag).length
}

function intervalOf(row: ForecastRankingRow): string {
  if (row.insufficientFlag || row.lowerBound === null || row.upperBound === null) {
    return '—'
  }
  return `${formatNumber(row.lowerBound)} ~ ${formatNumber(row.upperBound)}`
}

function formatNumber(value: number | null | undefined): string {
  if (value === null || value === undefined) {
    return '—'
  }
  return Math.round(value * 10) / 10 + ''
}

function formatPercent(value: number | null | undefined): string {
  if (value === null || value === undefined) {
    return '—'
  }
  return `${(value * 100).toFixed(1)}%`
}
</script>

<style scoped>
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 12px;
  margin: 12px 0;
}

.kpi {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 12px;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  background: #f8fafc;
}

.kpi-label {
  font-size: 12px;
  color: #64748b;
}

.table-scroll {
  overflow-x: auto;
}

.rank-table th,
.rank-table td {
  padding: 9px 12px;
  white-space: nowrap;
  vertical-align: middle;
}

.rank-table th {
  color: #64748b;
  font-size: 12px;
  font-weight: 600;
}

.rank-table tbody tr {
  cursor: pointer;
}

.rank-table tbody tr.selected {
  background: #eff6ff;
}

.rank-table .negative {
  color: #b91c1c;
}

.badge {
  display: inline-flex;
  align-items: center;
  padding: 2px 10px;
  border-radius: 999px;
  background: #fef3c7;
  color: #92400e;
  font-size: 12px;
}

.tag {
  display: inline-block;
  padding: 1px 8px;
  border-radius: 999px;
  background: #e0f2fe;
  color: #075985;
  font-size: 12px;
}

.tag-warn {
  background: #fef3c7;
  color: #92400e;
}
</style>
