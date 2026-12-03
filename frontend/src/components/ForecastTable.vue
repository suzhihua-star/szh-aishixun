<template>
  <table class="table">
    <thead>
      <tr>
        <th>年份</th>
        <th>预测（区间）</th>
        <th>状态</th>
        <th>方法说明</th>
        <th>复算差异</th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="row in results" :key="row.id">
        <td>{{ row.forecastYear }}</td>
        <td :class="{ muted: row.insufficientFlag }">{{ label(row) }}</td>
        <td><span class="badge" :class="{ 'badge-warn': row.insufficientFlag }">{{ row.insufficientFlag ? '样本不足' : row.status }}</span></td>
        <td class="muted">{{ row.methodNote || '—' }}</td>
        <td class="muted">{{ row.recomputeDiff === null ? '—' : row.recomputeDiff }}</td>
      </tr>
    </tbody>
  </table>
</template>

<script setup lang="ts">
import type { ForecastResultRow } from '../types/api'

defineProps<{ results: ForecastResultRow[]; label: (row: ForecastResultRow) => string }>()
</script>
