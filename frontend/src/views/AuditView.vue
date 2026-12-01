<template>
  <section>
    <h2>审计日志</h2>
    <p class="muted">只读；导出动作本身也会写入审计（AC-20 / AC-22）。</p>
    <form class="card" @submit.prevent="load">
      <label>开始日期<input v-model="from" type="date" required /></label>
      <label>结束日期<input v-model="to" type="date" required /></label>
      <button class="button">查询</button>
      <button class="button ghost" type="button" @click="exportCsv">导出 CSV</button>
    </form>

    <p v-if="error" class="error">{{ error }}</p>
    <table v-if="rows.length" class="table">
      <thead><tr><th>时间</th><th>用户</th><th>事件</th><th>对象</th><th>结果</th></tr></thead>
      <tbody>
        <tr v-for="(row, index) in rows" :key="index">
          <td>{{ row.event_time }}</td>
          <td>{{ row.username || '—' }}</td>
          <td>{{ row.event_type }}</td>
          <td>{{ row.object_type }}:{{ row.object_id }}</td>
          <td>{{ row.result }}</td>
        </tr>
      </tbody>
    </table>
    <p v-else class="muted">按日期范围查询后展示审计记录。</p>
  </section>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { apiBaseUrl } from '../utils/env'
import { ApiError, get } from '../api/client'

interface AuditRow {
  event_time: string
  username: string | null
  event_type: string
  object_type: string | null
  object_id: string | null
  result: string
}

const rows = ref<AuditRow[]>([])
const error = ref<string | null>(null)
const from = ref('')
const to = ref('')

async function load(): Promise<void> {
  error.value = null
  try {
    rows.value = (await get<AuditRow[]>('/audit/logs', { from: from.value, to: to.value, limit: 100 })) ?? []
  } catch (err) {
    error.value = err instanceof ApiError ? err.message : '审计日志加载失败'
  }
}

function exportCsv(): void {
  const url = `${apiBaseUrl()}/audit/export?from=${from.value}&to=${to.value}`
  window.open(url, '_blank')
}
</script>
