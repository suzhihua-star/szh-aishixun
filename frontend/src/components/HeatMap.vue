<template>
  <div class="card">
    <h3>热度热力图</h3>
    <p class="note">行为数值最高的对象（按合计降序），列为时间期；颜色越深表示数值越大。</p>
    <p v-if="rows.length === 0 || periods.length === 0" class="note">当前快照没有可展示的数值。</p>
    <div v-else class="heatmap-wrap">
      <table class="heatmap">
        <thead>
          <tr>
            <th class="heat-corner">对象</th>
            <th v-for="period in periods" :key="period">{{ formatPeriod(period) }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.key">
            <th class="heat-label">{{ row.label }}</th>
            <td v-for="cell in row.cells" :key="cell.period" :style="{ background: shade(cell.intensity) }">
              {{ cell.value }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { formatPeriod } from '../stores/analysis'
import type { HeatRow } from '../stores/analysis'

defineProps<{ rows: HeatRow[]; periods: string[] }>()

/** 线性透明度 0.06–0.92，保证 0 值也可辨识但不抢视线。 */
function shade(intensity: number): string {
  const alpha = Math.max(0.06, Math.min(0.92, intensity))
  return `rgba(29, 78, 216, ${alpha.toFixed(2)})`
}
</script>
