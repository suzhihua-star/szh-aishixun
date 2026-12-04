<script setup lang="ts">
import type { ProposalEvidence } from '../types/api'

defineProps<{ items: ProposalEvidence[] }>()

function refText(item: ProposalEvidence): string {
  if (item.statSnapshotId) {
    return `统计快照 #${item.statSnapshotId}`
  }
  if (item.forecastResultId) {
    return `预测结果 #${item.forecastResultId}`
  }
  if (item.recordVersionId) {
    return `数据版本 #${item.recordVersionId}`
  }
  return item.evidenceType === 'DATA' ? '数据与缺口说明' : '说明'
}
</script>

<template>
  <div class="card">
    <h2>依据链（{{ items.length }}）</h2>
    <p class="muted">每条建议都必须能回到统计快照、预测结果或数据版本；只有说明没有引用的依据不算数。</p>
    <ul v-if="items.length" class="evidence-list">
      <li v-for="(item, index) in items" :key="index">
        <span class="badge">{{ item.evidenceType }}</span>
        <span class="mono">{{ refText(item) }}</span>
        <span class="muted">{{ item.note || '—' }}</span>
      </li>
    </ul>
    <p v-else class="empty">没有依据记录，这条建议不应进入评审。</p>
  </div>
</template>
