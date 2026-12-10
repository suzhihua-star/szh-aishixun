<template>
  <section>
    <h2>技能复核</h2>
    <p class="muted">
      关键字段必须人工复核后才进入统计（INV-04）；合并会迁移引用并保留版本记录（AC-11）。
    </p>
    <p v-if="store.error" class="error">{{ store.error }}</p>

    <div class="card">
      <div class="section-head">
        <h3>待复核抽取结果（{{ store.pending.length }}）</h3>
        <div class="row-actions">
          <select v-model.number="extractLimit" class="input" :disabled="extracting">
            <option :value="5">5 个岗位</option>
            <option :value="10">10 个岗位</option>
            <option :value="20">20 个岗位</option>
          </select>
          <button class="button" :disabled="extracting || store.saving" @click="runExtract">
            {{ extracting ? (extractText || 'AI 抽取中…') : 'AI 抽取' }}
          </button>
        </div>
      </div>
      <p class="muted">
        调用 MiMo 从岗位描述中抽取技能候选；结果按关键字段入库，必须人工复核后才进入统计（INV-04）。
      </p>
      <p v-if="store.loading" class="muted">加载中…</p>
      <EmptyState
        v-else-if="store.pending.length === 0"
        compact
        title="暂无待复核结果"
        description="抽取任务完成后，低置信候选会进入这里等待人工复核。"
      />
      <table v-else class="table">
        <thead>
          <tr>
            <th>候选技能</th><th>分级</th><th>置信度</th><th>模型版本</th><th>岗位</th><th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in store.pending" :key="item.id">
            <td>{{ item.candidateText }}</td>
            <td><RiskBadge :risk="item.fieldRisk" /></td>
            <td class="mono">{{ item.confidence ?? '—' }}</td>
            <td class="mono">{{ item.modelVersion }}</td>
            <td class="mono">{{ item.jobId }}</td>
            <td>
              <div class="row-actions">
                <button class="chip-action" @click="decideResult(item.id, true)">通过</button>
                <button class="chip-action danger" @click="decideResult(item.id, false)">驳回</button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="card">
      <div class="section-head">
        <h3>技能标签（{{ store.skills.length }}）</h3>
        <span class="muted">修正、合并与别名都会留痕</span>
      </div>
      <div class="toolbar">
        <input v-model="keyword" class="input" placeholder="按名称或编码搜索" @keyup.enter="search" />
        <select v-model="status" class="input" @change="search">
          <option value="">全部状态</option>
          <option value="ACTIVE">生效</option>
          <option value="PENDING">待启用</option>
          <option value="MERGED">已合并</option>
          <option value="DISABLED">停用</option>
        </select>
        <button class="link" @click="search">搜索</button>
      </div>
      <p v-if="store.skills.length === 0" class="muted">没有匹配的技能标签。</p>
      <table v-else class="table">
        <thead>
          <tr>
            <th>编码</th><th>名称</th><th>类型</th><th>状态</th><th>别名</th><th>版本</th><th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in store.skills" :key="item.id">
            <td class="mono">{{ item.skillCode }}</td>
            <td>{{ item.skillName }}</td>
            <td>{{ item.skillType }}</td>
            <td><span class="status-pill" :class="`is-${item.status.toLowerCase()}`">{{ statusLabel(item.status) }}</span></td>
            <td class="mono">{{ item.aliasCount }}</td>
            <td class="mono">{{ item.versionNo }}</td>
            <td>
              <div class="row-actions">
                <button class="chip-action" @click="openDialog('merge', item)">合并</button>
                <button class="chip-action" @click="openDialog('rename', item)">更名</button>
                <button class="chip-action" @click="openDialog('alias', item)">别名</button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <SkillDialog
      :open="dialog.open"
      :mode="dialog.mode"
      :skill="dialog.skill"
      :candidates="mergeCandidates"
      :saving="store.saving"
      @close="dialog.open = false"
      @submit="onSubmit"
    />
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive } from 'vue'
import { ref } from 'vue'
import RiskBadge from '../components/RiskBadge.vue'
import EmptyState from '../components/EmptyState.vue'
import SkillDialog from '../components/SkillDialog.vue'
import { useSkillStore } from '../stores/skill'
import { useToast } from '../stores/toast'
import type { SkillView } from '../types/api'

const store = useSkillStore()
const toast = useToast()
const keyword = ref('')
const status = ref('')
const extractLimit = ref(5)
const extracting = ref(false)
const extractText = ref('')

/**
 * 触发一次 AI 抽取：后端挑选尚无结果的岗位，调 MiMo 抽取后写入 PENDING 复核队列。
 * 没有配置 MIMO_API_KEY 时后端返回「AI 服务不可用」，这里按普通错误提示。
 */
async function runExtract(): Promise<void> {
  extracting.value = true
  extractText.value = '正在入队…'
  const result = await store.runExtract(extractLimit.value, (done, total) => {
    extractText.value = total > 0 ? `已处理 ${done}/${total}` : '抽取中…'
  })
  extracting.value = false
  extractText.value = ''
  if (result && result.status === 'FAILED') {
    toast.push(`AI 抽取失败：${String(result.error ?? '未知原因')}`, 'error')
  } else if (result) {
    toast.push(`AI 抽取完成：处理 ${result.processed ?? 0} 个岗位，待复核 ${result.pending ?? 0} 条`, 'success')
  } else {
    toast.push(store.error ?? 'AI 抽取失败，请确认已配置 MIMO_API_KEY', 'error')
  }
}

const dialog = reactive<{ open: boolean; mode: 'rename' | 'alias' | 'merge'; skill: SkillView | null }>({
  open: false,
  mode: 'rename',
  skill: null
})

const mergeCandidates = computed(() =>
  store.skills.filter((item) => item.status === 'ACTIVE' && item.id !== dialog.skill?.id)
)

onMounted(async () => {
  await Promise.all([store.fetchSkills(), store.fetchPending()])
})

function search(): void {
  store.fetchSkills(status.value || undefined, keyword.value || undefined)
}

function statusLabel(value: string): string {
  const map: Record<string, string> = {
    ACTIVE: '生效',
    PENDING: '待启用',
    MERGED: '已合并',
    DISABLED: '停用'
  }
  return map[value] ?? value
}

async function decideResult(id: number, approve: boolean): Promise<boolean> {
  const ok = await store.decideResult(id, approve, approve ? '人工核验通过' : '依据不足')
  toast.push(ok ? (approve ? '已通过复核' : '已驳回该候选') : store.error || '复核失败', ok ? 'success' : 'error')
  return ok
}

function openDialog(mode: 'rename' | 'alias' | 'merge', skill: SkillView): void {
  dialog.mode = mode
  dialog.skill = skill
  dialog.open = true
}

async function onSubmit(payload: { mode: 'rename' | 'alias' | 'merge'; value: string; targetId: number }): Promise<void> {
  if (!dialog.skill) return
  let ok = false
  if (payload.mode === 'rename') {
    ok = await store.rename(dialog.skill.id, payload.value)
  } else if (payload.mode === 'alias') {
    ok = await store.addAlias(dialog.skill.id, payload.value)
  } else {
    ok = await store.merge(dialog.skill.id, payload.targetId)
  }
  toast.push(ok ? '已写入变更并记录版本' : store.error || '操作失败', ok ? 'success' : 'error')
  if (ok) {
    dialog.open = false
  }
}
</script>

<style scoped>
.section-head .row-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: nowrap;
}
.row-actions .input {
  width: auto;
  min-width: 120px;
}
</style>
