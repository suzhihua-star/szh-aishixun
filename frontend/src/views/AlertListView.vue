<template>
  <section>
    <h2>预警清单</h2>
    <p class="muted">每条预警包含对象、变化方向、幅度与判断依据；关闭需要填写原因（AC-15）。</p>

    <div class="toolbar">
      <select v-model="status" class="input" @change="reload">
        <option value="OPEN">待处理</option>
        <option value="CLOSED">已关闭</option>
        <option value="FALSE_POSITIVE">误报</option>
        <option value="">全部</option>
      </select>
      <router-link class="link" to="/forecast">返回预测</router-link>
    </div>

    <p v-if="store.error" class="error">{{ store.error }}</p>
    <p v-if="store.loading" class="muted">加载中…</p>

    <table v-if="store.alerts.length > 0" class="table">
      <thead>
        <tr>
          <th>类型</th>
          <th>对象</th>
          <th>区域</th>
          <th>方向</th>
          <th>幅度</th>
          <th>判断依据</th>
          <th>状态</th>
          <th>操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="alert in store.alerts" :key="alert.id">
          <td>{{ alert.alertType }}</td>
          <td>{{ alert.entityType }} #{{ alert.entityId ?? '—' }}</td>
          <td>{{ alert.regionCode || '—' }}</td>
          <td><span class="badge">{{ alert.direction === 'UP' ? '上升' : '下降' }}</span></td>
          <td>{{ (alert.magnitude * 100).toFixed(1) }}%</td>
          <td class="muted">{{ alert.basis }}</td>
          <td>{{ alert.status }}</td>
          <td>
            <template v-if="alert.status === 'OPEN' || alert.status === 'ACKED'">
              <input v-model.trim="reasons[alert.id]" class="input" placeholder="关闭原因" />
              <button class="link" :disabled="!reasons[alert.id]" @click="close(alert.id)">关闭</button>
            </template>
            <span v-else class="muted">{{ alert.closeReason || '—' }}</span>
          </td>
        </tr>
      </tbody>
    </table>
    <p v-else-if="!store.loading" class="note">当前筛选没有预警。</p>
  </section>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useForecastStore } from '../stores/forecast'

const store = useForecastStore()
const status = ref('OPEN')
const reasons = reactive<Record<number, string>>({})

function reload(): void {
  void store.loadAlerts(status.value)
}

async function close(alertId: number): Promise<void> {
  const reason = reasons[alertId]
  if (!reason) {
    return
  }
  await store.closeAlert(alertId, reason)
  if (store.alerts.find((alert) => alert.id === alertId)?.status !== 'OPEN') {
    delete reasons[alertId]
  }
}

onMounted(reload)
</script>
