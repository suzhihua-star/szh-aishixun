<template>
  <div class="card">
    <h3>趋势线 · {{ label }}</h3>
    <p v-if="points.length === 0" class="note">该对象在当前快照中没有时间序列数据。</p>
    <svg v-else class="trend-chart" :viewBox="`0 0 ${chart.width} ${chart.height}`" role="img" :aria-label="`${label} 趋势`">
      <line :x1="chart.left" :y1="chart.baseline" :x2="chart.right" :y2="chart.baseline" class="axis" />
      <line :x1="chart.left" :y1="chart.top" :x2="chart.left" :y2="chart.baseline" class="axis" />
      <polyline :points="chart.polyline" class="trend-line" />
      <circle v-for="point in chart.points" :key="point.period" :cx="point.x" :cy="point.y" r="3.5" class="trend-dot" />
      <text v-for="point in chart.points" :key="`${point.period}-label`" :x="point.x" :y="chart.baseline + 16" class="axis-label">
        {{ point.period }}
      </text>
      <text :x="chart.left - 6" :y="chart.top + 4" class="axis-label axis-label-end">{{ chart.max }}</text>
      <text :x="chart.left - 6" :y="chart.baseline + 4" class="axis-label axis-label-end">0</text>
    </svg>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { TrendPoint } from '../stores/analysis'

const props = defineProps<{ points: TrendPoint[]; label: string }>()

const chart = computed(() => {
  const width = 720
  const height = 220
  const left = 52
  const right = width - 16
  const top = 16
  const baseline = height - 28
  const max = Math.max(1, ...props.points.map((point) => point.value))
  const step = props.points.length > 1 ? (right - left) / (props.points.length - 1) : 0
  const points = props.points.map((point, index) => ({
    period: point.period,
    x: left + step * index,
    y: baseline - ((baseline - top) * point.value) / max
  }))
  return {
    width,
    height,
    left,
    right,
    top,
    baseline,
    max,
    points,
    polyline: points.map((point) => `${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' ')
  }
})
</script>
