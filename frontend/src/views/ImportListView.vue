<template>
  <section>
    <div class="page-head">
      <h1>导入管理</h1>
      <p>
        选择 CSV 文件（列：企业名称,岗位,省,市,发布日期,描述,最低月薪,最高月薪），逐行校验后整批入库。
        同一来源同一文件只入库一次（INV-08）。
      </p>
    </div>

    <div class="grid-2">
      <div class="card">
        <h2 class="card-title">上传文件</h2>
        <label
          class="dropzone"
          :class="{ dragging }"
          @dragover.prevent="dragging = true"
          @dragleave.prevent="dragging = false"
          @drop.prevent="onDrop"
        >
          <input type="file" accept=".csv,text/csv" hidden @change="onFile" />
          <svg viewBox="0 0 24 24" width="28" height="28" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M12 16V4m0 0 4 4m-4-4-4 4" />
            <path d="M4 15v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-3" />
          </svg>
          <strong>拖拽 CSV 到这里，或点击选择</strong>
          <span class="muted">UTF-8 / GBK 文本，单文件不超过 5 MB，首行为表头</span>
          <span v-if="fileName" class="file-chip">{{ fileName }} · {{ rows.length }} 行</span>
        </label>

        <div class="form-actions">
          <button class="button" :disabled="!rows.length || store.state === 'submitting'" @click="submit">
            {{ store.state === 'submitting' ? '提交中…' : '校验并入库' }}
          </button>
          <button class="button ghost" type="button" @click="downloadTemplate">下载模板</button>
          <button class="button ghost" type="button" :disabled="!rows.length" @click="clearFile">清空</button>
        </div>

        <p v-if="store.needsReview" class="warning">覆盖导入需要安全管理员复核（AC-25），请到「待复核」发起。</p>
        <p v-if="store.error" class="error">{{ store.error }}</p>
      </div>

      <div class="card">
        <h2 class="card-title">字段说明</h2>
        <table class="table table-compact">
          <thead><tr><th>列</th><th>字段</th><th>说明</th></tr></thead>
          <tbody>
            <tr><td class="mono">1</td><td>企业名称</td><td>必填，用于企业归并</td></tr>
            <tr><td class="mono">2</td><td>岗位</td><td>必填，同一企业下按名称归并</td></tr>
            <tr><td class="mono">3</td><td>省</td><td>必填，如 江苏</td></tr>
            <tr><td class="mono">4</td><td>市</td><td>必填，如 南京</td></tr>
            <tr><td class="mono">5</td><td>发布日期</td><td>yyyy-MM-dd</td></tr>
            <tr><td class="mono">6</td><td>描述</td><td>可空；空或过短会进待补全</td></tr>
            <tr><td class="mono">7–8</td><td>最低/最高月薪</td><td>数字，可空</td></tr>
          </tbody>
        </table>
      </div>
    </div>

    <ImportErrorTable v-if="parseErrors.length" :errors="parseErrors" />

    <div v-if="store.batch" class="card">
      <h2 class="card-title">处理结果</h2>
      <p>
        批次 <strong>{{ store.batch.batchNo }}</strong> ｜ 状态 {{ statusLabel(store.batch.status) }} ｜
        成功 {{ store.batch.successRows }} / 共 {{ store.batch.totalRows }}
      </p>
      <router-link :to="`/imports/${store.batch.batchId}`" class="button">查看批次</router-link>
    </div>

    <div class="card">
      <h2 class="card-title">最近批次</h2>
      <table v-if="store.history.length" class="table">
        <thead>
          <tr><th>批次号</th><th>状态</th><th>行数</th><th>成功</th><th>操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="batch in store.history" :key="batch.batchId">
            <td class="mono">{{ batch.batchNo }}</td>
            <td><span class="badge" :class="statusClass(batch.status)">{{ statusLabel(batch.status) }}</span></td>
            <td>{{ batch.totalRows }}</td>
            <td>{{ batch.successRows }}</td>
            <td><router-link class="link-action" :to="`/imports/${batch.batchId}`">查看</router-link></td>
          </tr>
        </tbody>
      </table>
      <EmptyState
        v-else
        compact
        title="还没有导入批次"
        description="上传第一个 CSV 后，批次记录会出现在这里。"
      />
    </div>
  </section>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import ImportErrorTable from '../components/ImportErrorTable.vue'
import EmptyState from '../components/EmptyState.vue'
import { useImportStore } from '../stores/import'
import type { ImportRowRequest } from '../types/api'

const store = useImportStore()
const fileName = ref('')
const rows = ref<ImportRowRequest[]>([])
const parseErrors = ref<{ rowNo: number; message: string }[]>([])
const dragging = ref(false)

const MAX_BYTES = 5 * 1024 * 1024

onMounted(() => {
  void store.loadHistory()
})

async function onFile(event: Event): Promise<void> {
  const file = (event.target as HTMLInputElement).files?.[0]
  await readFile(file)
}

async function onDrop(event: DragEvent): Promise<void> {
  dragging.value = false
  await readFile(event.dataTransfer?.files?.[0])
}

async function readFile(file?: File): Promise<void> {
  if (!file) {
    return
  }
  store.reset()
  parseErrors.value = []
  if (file.size > MAX_BYTES) {
    parseErrors.value = [{ rowNo: 0, message: '文件超过 5 MB，请拆分后再导入' }]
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
  const ok = await store.submit({
    sourceCode: 'ZL2024',
    fileName: fileName.value,
    fileHash: globalThis.crypto.randomUUID(),
    rows: rows.value
  })
  if (ok) {
    void store.loadHistory()
  }
}

function clearFile(): void {
  fileName.value = ''
  rows.value = []
  parseErrors.value = []
  store.reset()
}

function downloadTemplate(): void {
  const content =
    '企业名称,岗位,省,市,发布日期,描述,最低月薪,最高月薪\n' +
    '示例科技有限公司,Java开发工程师,江苏,南京,2024-06-01,负责后端服务开发与维护,9000,14000\n'
  const blob = new Blob(['\uFEFF' + content], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = 'import-template.csv'
  anchor.click()
  URL.revokeObjectURL(url)
}

function statusLabel(status: string): string {
  const labels: Record<string, string> = {
    IMPORTED: '已入库',
    REVIEWING: '待复核',
    REJECTED: '已驳回',
    VALIDATING: '校验中',
    FAILED: '失败'
  }
  return labels[status] ?? status
}

function statusClass(status: string): string {
  if (status === 'IMPORTED') {
    return 'success'
  }
  if (status === 'REVIEWING' || status === 'VALIDATING') {
    return 'warning'
  }
  if (status === 'REJECTED' || status === 'FAILED') {
    return 'danger'
  }
  return ''
}
</script>
