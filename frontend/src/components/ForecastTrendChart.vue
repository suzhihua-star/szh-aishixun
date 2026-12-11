<template>
  <div class="card">
    <h3>需求趋势 · {{ label }}</h3>
    <p v-if="chart.points.length === 0" class="note">该对象在当前快照中没有可绘制的历史序列。</p>
    <template v-else>
      <p class="note">
        历史点为月度需求；预测点换算为「年均月需求」（年值 ÷ 12），色带为 95% 预测区间；
        缺失月份留白，不跨缺口连线。
      </p>
      <div class="trend-scroll">
        <svg
          class="trend-chart"
          :width="chart.width"
          :height="chart.height"
          :viewBox="`0 0 ${chart.width} ${chart.height}`"
          role="img"
          :aria-label="`${label} 需求趋势与预测区间`"
        >
          <line :x1="chart.left" :y1="chart.baseline" :x2="chart.right" :y2="chart.baseline" class="axis" />
          <line :x1="chart.left" :y1="chart.top" :x2="chart.left" :y2="chart.baseline" class="axis" />
          <rect
            v-for="band in chart.bands"
            :key="`band-${band.year}`"
            :x="band.x - 7"
            :y="band.yTop"
            :width="14"
            :height="Math.max(1, band.yBottom - band.yTop)"
            class="trend-band"
          />
          <polyline
            v-for="(line, index) in chart.historyLines"
            :key="`h-${index}`"
            :points="line"
            class="trend-line"
          />
          <polyline :points="chart.forecastLink" class="trend-link" />
          <circle
            v-for="point in chart.historyPoints"
            :key="point.label"
            :cx="point.x"
            :cy="point.y"
            r="2.6"
            class="trend-dot"
          />
          <circle
            v-for="point in chart.forecastPoints"
            :key="`f-${point.year}`"
            :cx="point.x"
            :cy="point.y"
            r="4"
            class="trend-dot forecast-dot"
          />
          <text
            v-for="point in chart.labels"
            :key="`l-${point.label}-${point.x}`"
            :x="point.x"
            :y="chart.baseline + 16"
            class="axis-label"
          >
            {{ point.label }}
          </text>
          <text :x="chart.left - 6" :y="chart.top + 4" class="axis-label axis-label-end">{{ chart.max }}</text>
          <text :x="chart.left - 6" :y="chart.baseline + 4" class="axis-label axis-label-end">0</text>
        </svg>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ForecastRankingRow, ForecastSeriesPoint } from '../types/api'

const props = defineProps<{ history: ForecastSeriesPoint[]; forecasts: ForecastRankingRow[]; label: string }>()

interface SeriesPoint {
  label: string
  value: number
  lower?: number | null
  upper?: number | null
  year?: number
  month?: number
}

function monthIndex(period: string): number | undefined {
  const [year, month] = period.split('-')
  const y = Number(year)
  const m = Number(month)
  return Number.isFinite(y) && Number.isFinite(m) ? y * 12 + (m - 1) : undefined
}

const chart = computed(() => {
  const height = 240
  const left = 56
  const top = 20
  const baseline = height - 30
  const rows = props.forecasts
    .filter((row) => !row.insufficientFlag && row.forecastValue > 0)
    .slice()
    .sort((a, b) => a.forecastYear - b.forecastYear)

  const series: SeriesPoint[] = props.history.map((point) => ({
    label: point.period.slice(0, 7),
    value: Number(point.metricValue) || 0,
    month: monthIndex(point.period)
  }))
  for (const row of rows) {
    series.push({
      label: String(row.forecastYear),
      value: row.forecastValue / 12,
      lower: row.lowerBound === null ? null : row.lowerBound / 12,
      upper: row.upperBound === null ? null : row.upperBound / 12,
      year: row.forecastYear,
      // 年值落在该年年中，避免把下一年的预测画在 12 月之后。
      month: row.forecastYear * 12 + 5
    })
  }
  const maxRaw = Math.max(1, ...series.map((point) => point.upper ?? point.value))
  const max = Math.ceil(maxRaw * 1.1)
  // 固定画布宽度：几十期月度序列也完整落在卡片内，避免横向滚动把预测点挤出可视区。
  const width = 1024
  const right = width - 44
  const months = series
    .map((point) => point.month)
    .filter((month): month is number => month !== undefined)
  const minMonth = months.length > 0 ? Math.min(...months) : 0
  const maxMonth = months.length > 0 ? Math.max(...months) : 0
  const span = Math.max(1, maxMonth - minMonth)
  const x = (point: SeriesPoint): number =>
    left + ((point.month ?? minMonth) - minMonth) * (right - left) / span
  const y = (value: number): number => baseline - ((baseline - top) * value) / max

  const historyPoints = series
    .filter((point) => point.year === undefined)
    .map((point) => ({ label: point.label, month: point.month ?? 0, x: x(point), y: y(point.value) }))
  const forecastPoints = series
    .filter((point) => point.year !== undefined)
    .map((point) => ({ year: point.year as number, x: x(point), y: y(point.value) }))
  const bands = series
    .filter((point) => point.year !== undefined && point.lower !== null && point.upper !== null)
    .map((point) => ({
      year: point.year as number,
      x: x(point),
      yTop: y(point.upper as number),
      yBottom: y(point.lower as number)
    }))
  // 缺月的序列不跨缺口连线：把历史点按「连续月份」切成多段折线。
  const historyLines: string[] = []
  let run: typeof historyPoints = []
  for (const point of historyPoints) {
    if (run.length > 0 && point.month - run[run.length - 1].month > 1) {
      historyLines.push(run.map((item) => `${item.x.toFixed(1)},${item.y.toFixed(1)}`).join(' '))
      run = []
    }
    run.push(point)
  }
  if (run.length > 0) {
    historyLines.push(run.map((item) => `${item.x.toFixed(1)},${item.y.toFixed(1)}`).join(' '))
  }
  const linkPoints = [...historyPoints.slice(-1), ...forecastPoints]
  const forecastLink = linkPoints.map((point) => `${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' ')
  // 只在每年 1 月与预测年打标签；相邻标签不足 34px 时省略，避免横轴文字重叠。
  const labelCandidates = series
    .map((point) => ({ label: point.label, x: x(point) }))
    .filter((point) => point.label.endsWith('-01') || point.label.length === 4)
  const labels = labelCandidates.filter(
    (point, index) => index === 0 || point.x - labelCandidates[index - 1].x >= 34
  )
  return {
    width,
    height,
    left,
    right,
    top,
    baseline,
    max,
    points: series,
    historyPoints,
    forecastPoints,
    bands,
    historyLines,
    forecastLink,
    labels
  }
})
</script>
