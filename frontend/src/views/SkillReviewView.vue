<template>
  <section>
    <h2>技能复核</h2>
    <p class="muted">
      关键字段必须人工复核后才进入统计（INV-04）；合并会迁移引用并保留版本记录（AC-11）。
    </p>
    <p v-if="store.error" class="error">{{ store.error }}</p>

    <div class="card">
      <h3>待复核抽取结果（{{ store.pending.length }}）</h3>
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
            <td>{{ item.confidence ?? '—' }}</td>
            <td>{{ item.modelVersion }}</td>
            <td>{{ item.jobId }}</td>
            <td>
              <button class="link" @click="decideResult(item.id, true)">通过</button>
              <button class="link danger" @click="decideResult(item.id, false)">驳回</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="card">
      <h3>技能标签（{{ store.skills.length }}）</h3>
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
            <td>{{ item.skillCode }}</td>
            <td>{{ item.skillName }}</td>
            <td>{{ item.skillType }}</td>
            <td>{{ statusLabel(item.status) }}</td>
            <td>{{ item.aliasCount }}</td>
            <td>{{ item.versionNo }}</td>
            <td>
              <button class="link" @click="startMerge(item)">合并到…</button>
              <button class="link" @click="rename(item)">修正名称</button>
              <button class="link" @click="addAlias(item)">加别名</button>
            </td>
          </tr>
        </tbody>
      </table>

      <div v-if="mergeSource" class="merge-box">
        <span>把「{{ mergeSource.skillName }}」合并到：</span>
        <select v-model.number="mergeTargetId" class="input">
          <option :value="0" disabled>选择目标技能</option>
          <option
            v-for="item in mergeCandidates"
            :key="item.id"
            :value="item.id"
          >{{ item.skillName }}（{{ item.skillCode }}）</option>
        </select>
        <button class="link" :disabled="mergeTargetId === 0 || store.saving" @click="confirmMerge">确认合并</button>
        <button class="link" @click="cancelMerge">取消</button>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import RiskBadge from '../components/RiskBadge.vue'
import EmptyState from '../components/EmptyState.vue'
import { useSkillStore } from '../stores/skill'
import type { SkillView } from '../types/api'

const store = useSkillStore()
const keyword = ref('')
const status = ref('')
const mergeSource = ref<SkillView | null>(null)
const mergeTargetId = ref(0)

const mergeCandidates = computed(() =>
  store.skills.filter((item) => item.status === 'ACTIVE' && (!mergeSource.value || item.id !== mergeSource.value.id))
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

function decideResult(id: number, approve: boolean): void {
  store.decideResult(id, approve, approve ? '人工核验通过' : '依据不足')
}

function rename(item: SkillView): void {
  const next = window.prompt('输入修正后的标准名', item.skillName)
  if (next && next.trim() && next.trim() !== item.skillName) {
    store.rename(item.id, next.trim())
  }
}

function addAlias(item: SkillView): void {
  const alias = window.prompt('输入同义别名（如英文名、缩写）')
  if (alias && alias.trim()) {
    store.addAlias(item.id, alias.trim())
  }
}

function startMerge(item: SkillView): void {
  mergeSource.value = item
  mergeTargetId.value = 0
}

function cancelMerge(): void {
  mergeSource.value = null
  mergeTargetId.value = 0
}

function confirmMerge(): void {
  if (!mergeSource.value || mergeTargetId.value === 0) {
    return
  }
  store.merge(mergeSource.value.id, mergeTargetId.value).then((ok) => {
    if (ok) {
      cancelMerge()
    }
  })
}
</script>
