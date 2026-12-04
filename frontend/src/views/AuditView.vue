<template>
  <section class="page">
    <div class="page-head">
      <div>
        <h2>审计日志</h2>
        <p class="muted">只读视图：任何角色都不能修改或删除日志；导出动作本身也会写入审计（AC-20 / AC-22）。</p>
      </div>
      <button class="button" type="button" @click="dialogOpen = true">导出 CSV</button>
    </div>

    <div class="notice">
      <strong>只读</strong>
      <span>日志由触发器保护（禁止 UPDATE / DELETE）；审计员、系统管理员、安全管理员可查看。</span>
    </div>

    <form class="card toolbar" @submit.prevent="audit.load()">
      <label class="field-inline">开始<input v-model="audit.filters.from" type="date" required /></label>
      <label class="field-inline">结束<input v-model="audit.filters.to" type="date" required /></label>
      <label class="field-inline">用户 ID<input v-model="audit.filters.userId" type="number" min="0" placeholder="全部" /></label>
      <label class="field-inline">
        事件
        <select v-model="audit.filters.eventType">
          <option value="">全部</option>
          <option v-for="type in eventTypes" :key="type" :value="type">{{ type }}</option>
        </select>
      </label>
      <label class="field-inline">
        结果
        <select v-model="audit.filters.result">
          <option value="">全部</option>
          <option value="SUCCESS">SUCCESS</option>
          <option value="DENIED">DENIED</option>
          <option value="FAILED">FAILED</option>
        </select>
      </label>
      <button class="button" :disabled="audit.loading">{{ audit.loading ? '查询中…' : '查询' }}</button>
    </form>

    <p v-if="audit.exportedAt" class="notice">
      <strong>已导出</strong>
      <span>生成时间 {{ audit.exportedAt }} · 操作人 {{ audit.exportedBy }}；导出动作已写入审计。</span>
    </p>
    <p v-if="audit.error" class="error">{{ audit.error }}</p>

    <div v-if="audit.rows.length" class="card">
      <table class="table">
        <thead>
          <tr><th>时间</th><th>用户</th><th>事件</th><th>对象</th><th>结果</th></tr>
        </thead>
        <tbody>
          <tr v-for="row in audit.rows" :key="row.id">
            <td class="mono">{{ formatTs(row.event_time) }}</td>
            <td>{{ row.username || '系统' }}</td>
            <td><span class="badge">{{ row.event_type }}</span></td>
            <td class="mono">{{ row.object_type }}:{{ row.object_id }}</td>
            <td>
              <span :class="['badge', row.result === 'SUCCESS' ? 'badge-ok' : 'badge-warn']">{{ row.result }}</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-else-if="!audit.loading" class="card muted">选择日期范围后查询；默认最近 7 天。</p>

    <AuditExportDialog :open="dialogOpen" :default-from="audit.filters.from" :default-to="audit.filters.to"
      :exporting="audit.exporting" @close="dialogOpen = false" @export="onExport" />
  </section>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import AuditExportDialog from '../components/AuditExportDialog.vue'
import { useAuditStore } from '../stores/audit'

const audit = useAuditStore()
const dialogOpen = ref(false)

const eventTypes = [
  'LOGIN', 'LOGOUT', 'LOGIN_FAIL', 'LOGIN_LOCKED', 'PERM_GRANT', 'PERM_REVOKE',
  'DATA_IMPORT', 'DATA_EXPORT', 'AI_EXTRACT', 'AI_REVIEW', 'FORECAST_PUBLISH',
  'PROPOSAL_SUBMIT', 'PROPOSAL_REVIEW', 'PUBLISH', 'OTHER'
]

function formatTs(value: string): string {
  return value ? value.replace('T', ' ').slice(0, 19) : ''
}

onMounted(() => audit.load())

async function onExport(range: { from: string; to: string }): Promise<void> {
  audit.filters.from = range.from
  audit.filters.to = range.to
  const ok = await audit.exportCsv()
  if (ok) {
    dialogOpen.value = false
  }
}
</script>
