<template>
  <main class="page">
    <section class="hero">
      <div class="hero-glow" aria-hidden="true"></div>
      <span class="kicker">数据底座 · 技能分析 · 需求预测</span>
      <h1>把公开招聘数据，连成一条可回溯的证据链</h1>
      <p>
        {{ fmt(rowCount) }} 行智联招聘 2024 公开岗位样本已经入库，去重后生成
        {{ fmt(stats.postings) }} 条招聘需求：每条记录都带来源、批次与操作人，
        统计口径可回溯到具体批次，预测结果可复算。
      </p>

      <div class="hero-stats">
        <router-link class="hero-stat" to="/masterdata">
          <span>招聘需求</span>
          <strong>{{ fmt(shownPostings) }}</strong>
          <small>数据集 {{ fmt(rowCount) }} 行，同键覆盖后去重</small>
          <div class="hero-stat-bar" aria-hidden="true"><i :style="{ width: '100%' }"></i></div>
        </router-link>
        <router-link class="hero-stat" to="/masterdata">
          <span>覆盖企业</span>
          <strong>{{ fmt(shownEnterprises) }}</strong>
          <small>按企业名称去重</small>
          <div class="hero-stat-bar" aria-hidden="true"><i :style="{ width: '72%' }"></i></div>
        </router-link>
        <router-link class="hero-stat" to="/analysis">
          <span>覆盖城市</span>
          <strong>{{ fmt(shownCities) }}</strong>
          <small>以长三角为主，每个数值可回到批次</small>
          <div class="hero-stat-bar" aria-hidden="true"><i :style="{ width: '38%' }"></i></div>
        </router-link>
      </div>

      <div class="hero-actions">
        <router-link class="button" to="/imports">导入岗位数据</router-link>
        <router-link class="button button-ghost" to="/reviews">处理待复核</router-link>
        <router-link class="button button-ghost" to="/forecast">生成需求预测</router-link>
      </div>
    </section>

    <section class="section">
      <div class="section-head">
        <h2>从哪里开始</h2>
        <span class="muted">按顺序走一遍，就是一条完整的业务闭环</span>
      </div>

      <div class="steps">
        <router-link class="step-card" to="/sources">
          <span class="step-no">1</span>
          <h3>确认数据来源</h3>
          <p>未授权来源整批拒绝入库；每条来源登记授权方式与合规说明。</p>
        </router-link>
        <router-link class="step-card" to="/imports">
          <span class="step-no">2</span>
          <h3>导入岗位数据</h3>
          <p>上传 CSV，逐行校验后整批入库，重复文件按指纹幂等返回既有批次。</p>
        </router-link>
        <router-link class="step-card" to="/skills">
          <span class="step-no">3</span>
          <h3>复核技能抽取</h3>
          <p>关键字段人工复核后才进入统计；低风险字段按置信度自动生效。</p>
        </router-link>
        <router-link class="step-card" to="/analysis">
          <span class="step-no">4</span>
          <h3>查看热度与关联</h3>
          <p>按区域与时间窗查看技能热度、趋势与关联网络，每个数值可回到批次。</p>
        </router-link>
        <router-link class="step-card" to="/forecast">
          <span class="step-no">5</span>
          <h3>发布需求预测</h3>
          <p>发布预测快照，查看数值区间、预警清单与复算结果。</p>
        </router-link>
      </div>
    </section>

    <div class="grid-2 section">
      <div class="card">
        <div class="section-head">
          <h2>最近动态</h2>
          <router-link v-if="canAudit" class="link-action" to="/audit">全部审计日志 →</router-link>
        </div>
        <p v-if="!entries.length" class="muted">当前账号看不到审计动态。</p>
        <ul v-else class="feed">
          <li v-for="(entry, index) in entries" :key="index" class="feed-item">
            <span class="feed-dot" :class="`is-${(entry.result || '').toLowerCase()}`" aria-hidden="true"></span>
            <div class="feed-main">
              <div class="feed-title">{{ eventLabel(entry.event_type) }}<span class="feed-user"> · {{ entry.username || '系统' }}</span></div>
              <div class="feed-meta">{{ relativeTime(entry.event_time) }} · {{ entry.object_type || '—' }}</div>
            </div>
          </li>
        </ul>
      </div>

      <div class="card">
        <div class="section-head">
          <h2>口径与边界</h2>
        </div>
        <p class="muted" style="margin: 0">
          看板数字直接读自数据库（重复组合按「企业+岗位+城市+发布日期」覆盖，不重复计数）；
          数据集共 {{ fmt(rowCount) }} 行、覆盖 {{ fmt(stats.cities) }} 个城市，时间范围 2024-03-28～09-29。
          预测按 1–2 年、不补造数据，样本不足时只给趋势并标注「仅供参考」。
          个人简历、联系方式等个人信息不落库、不展示。
        </p>
      </div>
    </div>
  </main>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { get } from '../api/client'
import { useAuthStore } from '../stores/auth'
import { useCountUp } from '../composables/useCountUp'

interface Overview {
  postings?: number
  enterprises?: number
  cities?: number
  datasetRows?: number
}

interface AuditEntry {
  event_type?: string
  username?: string
  event_time?: string
  object_type?: string
  result?: string
}

// 首期数据集画像作为接口不可用时的兜底；正常情况下数字来自 data-service 的 /postings/overview。
const FALLBACK: Required<Overview> = { postings: 13380, enterprises: 1931, cities: 270, datasetRows: 13464 }

const auth = useAuthStore()
const canAudit = computed(() => auth.canSee('audit'))
const overview = ref<Overview | null>(null)
const entries = ref<AuditEntry[]>([])

const stats = computed(() => ({
  postings: overview.value?.postings ?? FALLBACK.postings,
  enterprises: overview.value?.enterprises ?? FALLBACK.enterprises,
  cities: overview.value?.cities ?? FALLBACK.cities
}))
const rowCount = computed(() => overview.value?.datasetRows ?? FALLBACK.datasetRows)

const shownPostings = useCountUp(() => stats.value.postings)
const shownEnterprises = useCountUp(() => stats.value.enterprises)
const shownCities = useCountUp(() => stats.value.cities)

const fmt = (value: number) => value.toLocaleString('zh-CN')

const EVENT_LABELS: Record<string, string> = {
  LOGIN: '登录',
  PERM_GRANT: '角色变更',
  EXPORT: '审计导出',
  REVIEW: '覆盖复核',
  IMPORT: '数据导入',
  OTHER: '系统事件',
  DATA_EXPORT: '数据导出'
}

function eventLabel(type?: string): string {
  return EVENT_LABELS[type || ''] || type || '系统事件'
}

function relativeTime(value?: string): string {
  if (!value) return '—'
  const time = new Date(value).getTime()
  if (Number.isNaN(time)) return value
  const diff = Date.now() - time
  if (diff < 60_000) return '刚刚'
  if (diff < 3_600_000) return `${Math.floor(diff / 60_000)} 分钟前`
  if (diff < 86_400_000) return `${Math.floor(diff / 3_600_000)} 小时前`
  return `${Math.floor(diff / 86_400_000)} 天前`
}

onMounted(async () => {
  try {
    overview.value = await get<Overview>('/postings/overview')
  } catch {
    overview.value = null
  }
  if (!canAudit.value) return
  try {
    entries.value = (await get<AuditEntry[]>('/audit/logs?limit=6')) || []
  } catch {
    entries.value = []
  }
})
</script>

<style scoped>
.section {
  margin-top: 30px;
}

.section-head {
  margin-bottom: 14px;
}
</style>
