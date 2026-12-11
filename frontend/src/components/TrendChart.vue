<template>
  <div class="card">
    <h3>趋势线 · {{ label }}</h3>
    <p v-if="points.length === 0" class="note">该对象在当前快照中没有时间序列数据。</p>
    <p v-else-if="points.length === 1" class="note">
      仅覆盖 1 个周期（{{ formatPeriod(points[0].period) }}），样本不足，无法形成趋势；请扩大时间窗口或补充复核数据。
    </p>
    <template v-else>
      <div ref="scrollEl" class="trend-scroll" @scroll="syncSlider">
        <svg
          class="trend-chart"
          :width="chart.width"
          :height="chart.height"
          :viewBox="`0 0 ${chart.width} ${chart.height}`"
          role="img"
          :aria-label="`${label} 趋势`"
        >
          <line :x1="chart.left" :y1="chart.baseline" :x2="chart.right" :y2="chart.baseline" class="axis" />
          <line :x1="chart.left" :y1="chart.top" :x2="chart.left" :y2="chart.baseline" class="axis" />
          <polyline :points="chart.polyline" class="trend-line" />
          <circle v-for="point in chart.points" :key="point.period" :cx="point.x" :cy="point.y" r="3.5" class="trend-dot" />
          <text v-for="point in chart.points" :key="`${point.period}-label`" :x="point.x" :y="chart.baseline + 16" class="axis-label">
            {{ formatPeriod(point.period) }}
          </text>
          <text :x="chart.left - 6" :y="chart.top + 4" class="axis-label axis-label-end">{{ chart.max }}</text>
          <text :x="chart.left - 6" :y="chart.baseline + 4" class="axis-label axis-label-end">0</text>
        </svg>
      </div>
      <label v-if="maxScroll > 0" class="trend-slider-label">
        <span class="muted">平移时间轴</span>
        <input
          v-model.number="sliderValue"
          class="trend-slider"
          type="range"
          min="0"
          :max="maxScroll"
          step="1"
          aria-label="平移趋势图时间轴"
          @input="scrollToSlider"
        />
      </label>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { formatPeriod } from '../stores/analysis'
import type { TrendPoint } from '../stores/analysis'

const props = defineProps<{ points: TrendPoint[]; label: string }>()

const scrollEl = ref<HTMLElement | null>(null)
const sliderValue = ref(0)
const maxScroll = ref(0)

const chart = computed(() => {
  const height = 220
  const left = 52
  const top = 16
  const baseline = height - 28
  // 每个时间点至少保留 64px，避免底部时间标签挤在一起；点少时保持 720px 最小宽度。
  const width = Math.max(720, left + 24 + Math.max(0, props.points.length - 1) * 64)
  const right = width - 16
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

function updateScrollMeta(): void {
  const el = scrollEl.value
  if (!el) {
    return
  }
  maxScroll.value = Math.max(0, el.scrollWidth - el.clientWidth)
  if (sliderValue.value > maxScroll.value) {
    sliderValue.value = maxScroll.value
  }
}

function syncSlider(): void {
  sliderValue.value = scrollEl.value?.scrollLeft ?? 0
}

function scrollToSlider(): void {
  if (scrollEl.value) {
    scrollEl.value.scrollLeft = sliderValue.value
  }
}

function resetScroll(): void {
  sliderValue.value = 0
  if (scrollEl.value) {
    scrollEl.value.scrollLeft = 0
  }
  updateScrollMeta()
}

onMounted(async () => {
  await nextTick()
  updateScrollMeta()
  window.addEventListener('resize', updateScrollMeta)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', updateScrollMeta)
})

watch(
  () => props.points,
  async () => {
    await nextTick()
    resetScroll()
  },
  { deep: true }
)
</script>
