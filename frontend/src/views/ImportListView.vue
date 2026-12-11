<template>
  <section>
    <div class="page-head">
      <h1>导入管理</h1>
      <p>
        选择与智联 19 列 Excel 表头一致的 CSV 文件，逐行校验后整批入库；省份由城市自动补齐。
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
          <span class="muted">UTF-8 / GBK 文本，单文件不超过 50 MB，首行为 19 列表头</span>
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
          <thead><tr><th>列</th><th>表头</th><th>说明</th></tr></thead>
          <tbody>
            <tr><td class="mono">1</td><td>企业名称</td><td>必填，用于企业归并</td></tr>
            <tr><td class="mono">2</td><td>招聘岗位</td><td>必填，同一企业下按名称归并</td></tr>
            <tr><td class="mono">3</td><td>工作城市</td><td>必填；省份由后端按城市补齐</td></tr>
            <tr><td class="mono">4</td><td>工作区域</td><td>可空，保留原始区域</td></tr>
            <tr><td class="mono">5–6</td><td>最低/最高月薪</td><td>数字，可空</td></tr>
            <tr><td class="mono">7</td><td>职位描述</td><td>可空；空或过短会进待补全</td></tr>
            <tr><td class="mono">8</td><td>学历要求</td><td>本科/大专/硕士…</td></tr>
            <tr><td class="mono">9</td><td>要求经验</td><td>如 1-3年、经验不限</td></tr>
            <tr><td class="mono">10</td><td>招聘人数</td><td>可空</td></tr>
            <tr><td class="mono">11</td><td>招聘类别</td><td>全职/实习/兼职…</td></tr>
            <tr><td class="mono">12</td><td>初级分类</td><td>写入岗位分类</td></tr>
            <tr><td class="mono">13–14</td><td>公司地点 / 工作地点</td><td>可空，保留原始地址</td></tr>
            <tr><td class="mono">15</td><td>招聘发布日期</td><td>必填，yyyy-MM-dd 或带时间</td></tr>
            <tr><td class="mono">16</td><td>招聘结束日期</td><td>可空</td></tr>
            <tr><td class="mono">17–18</td><td>招聘发布/结束年份</td><td>可空</td></tr>
            <tr><td class="mono">19</td><td>来源</td><td>可空，如 智联招聘</td></tr>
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
import {
  decodeCsvBytes,
  MAX_IMPORT_BYTES,
  parseZhilianCsv,
  ZHILIAN_CSV_HEADERS
} from '../utils/importCsv'

const store = useImportStore()
const fileName = ref('')
const fileHash = ref('')
const rows = ref<ImportRowRequest[]>([])
const parseErrors = ref<{ rowNo: number; message: string }[]>([])
const dragging = ref(false)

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
  fileName.value = ''
  fileHash.value = ''
  rows.value = []
  parseErrors.value = []
  if (file.size > MAX_IMPORT_BYTES) {
    parseErrors.value = [{ rowNo: 0, message: '文件超过 50 MB，请拆分后再导入' }]
    return
  }
  fileName.value = file.name
  const buffer = await file.arrayBuffer()
  fileHash.value = await sha256Hex(buffer)
  const text = decodeCsvBytes(buffer)
  const parsed = parseZhilianCsv(text)
  rows.value = parsed.rows
  parseErrors.value = parsed.errors
}

/** 同一文件重复导入时命中 INV-08；非安全上下文没有 subtle 时退回随机值。 */
async function sha256Hex(buffer: ArrayBuffer): Promise<string> {
  try {
    const digest = await globalThis.crypto?.subtle?.digest('SHA-256', buffer)
    if (!digest) {
      return ''
    }
    return Array.from(new Uint8Array(digest))
      .map((byte) => byte.toString(16).padStart(2, '0'))
      .join('')
  } catch {
    return ''
  }
}

async function submit(): Promise<void> {
  const ok = await store.submit({
    sourceCode: 'ZL2024',
    fileName: fileName.value,
    fileHash: fileHash.value || globalThis.crypto.randomUUID(),
    rows: rows.value
  })
  if (ok) {
    void store.loadHistory()
  }
}

function clearFile(): void {
  fileName.value = ''
  fileHash.value = ''
  rows.value = []
  parseErrors.value = []
  store.reset()
}

function downloadTemplate(): void {
  const example = [
    '示例科技有限公司', 'Java开发工程师', '南京', '雨花台区', '9000', '14000',
    '负责后端服务开发与维护', '本科', '1-3年', '2', '全职', '后端开发',
    '南京市雨花台区', '南京市雨花台区', '2026-01-01', '2026-02-01', '2026', '2026', '智联招聘'
  ]
  const content = ZHILIAN_CSV_HEADERS.join(',') + '\n' + example.join(',') + '\n'
  const blob = new Blob(['\uFEFF' + content], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = 'zhilian-19-columns-template.csv'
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
