<template>
  <section>
    <h2>导入管理</h2>
    <p class="muted">选择 CSV 文件（列：企业名称,岗位,省,市,发布日期,描述,最低月薪,最高月薪），逐行校验后整批入库。</p>

    <div class="card">
      <input type="file" accept=".csv,text/csv" @change="onFile" />
      <p v-if="fileName" class="muted">已选择：{{ fileName }}（{{ rows.length }} 行）</p>
      <button class="button" :disabled="!rows.length || store.state === 'submitting'" @click="submit">
        {{ store.state === 'submitting' ? '提交中…' : '校验并入库' }}
      </button>
    </div>

    <p v-if="store.state === 'error'" class="error">{{ store.error }}</p>
    <p v-if="store.needsReview" class="warning">覆盖导入需要安全管理员复核（AC-25），请到「待复核」发起。</p>

    <div v-if="store.batch" class="card">
      <h3>批次 {{ store.batch.batchNo }}</h3>
      <p>状态：{{ store.batch.status }} ｜ 成功 {{ store.batch.successRows }} / 共 {{ store.batch.totalRows }}</p>
      <router-link :to="`/imports/${store.batch.batchId}`" class="button">查看批次</router-link>
    </div>

    <ImportErrorTable v-if="parseErrors.length" :errors="parseErrors" />
  </section>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import ImportErrorTable from '../components/ImportErrorTable.vue'
import { useImportStore } from '../stores/import'
import type { ImportRowRequest } from '../types/api'

const store = useImportStore()
const fileName = ref('')
const rows = ref<ImportRowRequest[]>([])
const parseErrors = ref<{ rowNo: number; message: string }[]>([])

async function onFile(event: Event): Promise<void> {
  const file = (event.target as HTMLInputElement).files?.[0]
  if (!file) {
    return
  }
  fileName.value = file.name
  const text = await file.text()
  parseCsv(text)
}

function parseCsv(text: string): void {
  const errors: { rowNo: number; message: string }[] = []
  const parsed: ImportRowRequest[] = []
  const lines = text.split(/\r?\n/).filter((line) => line.trim().length > 0)
  lines.slice(1).forEach((line, index) => {
    const cells = line.split(',')
    if (cells.length < 8) {
      errors.push({ rowNo: index + 2, message: '列数不足 8 列' })
      return
    }
    parsed.push({
      rowNo: index + 1,
      enterpriseName: cells[0].trim(),
      jobName: cells[1].trim(),
      province: cells[2].trim(),
      city: cells[3].trim(),
      publishDate: cells[4].trim(),
      description: cells[5].trim() || null,
      salaryMin: Number(cells[6]) || null,
      salaryMax: Number(cells[7]) || null
    })
  })
  rows.value = parsed
  parseErrors.value = errors
}

async function submit(): Promise<void> {
  await store.submit({
    sourceCode: 'ZL2024',
    fileName: fileName.value,
    fileHash: 'client-' + fileName.value + '-' + rows.value.length,
    rows: rows.value
  })
}
</script>
