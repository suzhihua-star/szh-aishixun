<template>
  <span class="risk-badge" :class="risk === 'KEY' ? 'risk-key' : 'risk-low'" :title="hint">
    {{ risk === 'KEY' ? '关键字段' : '低风险' }}
  </span>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{ risk: 'KEY' | 'LOW' | string }>()

const hint = computed(() =>
  props.risk === 'KEY'
    ? '关键字段必须人工复核后才能进入统计（INV-04）'
    : '低风险字段达到置信度阈值后可自动生效，仍可人工复核'
)
</script>

<style scoped>
.risk-badge {
  display: inline-block;
  padding: 1px 8px;
  border-radius: 10px;
  font-size: 12px;
  line-height: 18px;
  white-space: nowrap;
}
.risk-key {
  color: #8a4b00;
  background: #fff1e0;
  border: 1px solid #f0c48a;
}
.risk-low {
  color: #1f5f3b;
  background: #e9f7ef;
  border: 1px solid #b7e0c8;
}
</style>
