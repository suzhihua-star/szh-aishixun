<template>
  <div v-if="open" class="confirm-overlay" role="dialog" aria-modal="true" aria-labelledby="export-title">
    <div class="confirm-box">
      <h3 id="export-title">导出审计报表</h3>
      <p class="muted">导出的 CSV 包含时间、用户、事件、对象与结果；导出动作会写入一条审计记录（AC-22）。</p>
      <label class="field-inline">开始日期<input v-model="from" type="date" required /></label>
      <label class="field-inline">结束日期<input v-model="to" type="date" required /></label>
      <p v-if="error" class="error">{{ error }}</p>
      <div class="toolbar">
        <button class="button" type="button" :disabled="exporting" @click="submit">
          {{ exporting ? '导出中…' : '下载 CSV' }}
        </button>
        <button class="button button-ghost" type="button" @click="$emit('close')">取消</button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'

const props = defineProps<{
  open: boolean
  defaultFrom: string
  defaultTo: string
  exporting: boolean
}>()
const emit = defineEmits<{
  (event: 'close'): void
  (event: 'export', range: { from: string; to: string }): void
}>()

const from = ref(props.defaultFrom)
const to = ref(props.defaultTo)
const error = ref('')

watch(() => props.open, (open) => {
  if (open) {
    from.value = props.defaultFrom
    to.value = props.defaultTo
    error.value = ''
  }
})

function submit(): void {
  if (from.value > to.value) {
    error.value = '开始日期不能晚于结束日期'
    return
  }
  emit('export', { from: from.value, to: to.value })
}
</script>
