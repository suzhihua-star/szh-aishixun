<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { KnowledgePointView } from '../types/api'

const MAX_FILE_SIZE = 5 * 1024 * 1024

const props = defineProps<{
  open: boolean
  knowledgePoints: KnowledgePointView[]
  loading: boolean
  uploading: boolean
  error: string | null
}>()

const emit = defineEmits<{
  close: []
  submit: [payload: { file: File; resourceCode: string; title?: string; kpIds: number[] }]
}>()

const fileInput = ref<HTMLInputElement | null>(null)
const resourceCode = ref('')
const title = ref('')
const selectedFile = ref<File | null>(null)
const selectedKps = ref<number[]>([])
const localError = ref('')
const dragging = ref(false)

const selectedSize = computed(() =>
  selectedFile.value ? formatSize(selectedFile.value.size) : ''
)

watch(
  () => props.open,
  (open) => {
    if (!open) {
      return
    }
    resourceCode.value = ''
    title.value = ''
    selectedFile.value = null
    selectedKps.value = []
    localError.value = ''
    dragging.value = false
    if (fileInput.value) {
      fileInput.value.value = ''
    }
  }
)

function formatSize(bytes: number): string {
  if (bytes < 1024) {
    return `${bytes} B`
  }
  if (bytes < 1024 * 1024) {
    return `${Math.max(1, Math.round(bytes / 1024))} KB`
  }
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

function chooseFile(): void {
  fileInput.value?.click()
}

function acceptFile(file: File | undefined): void {
  if (!file) {
    return
  }
  if (file.size > MAX_FILE_SIZE) {
    localError.value = '文件超过 5MB，请压缩后重试。'
    return
  }
  selectedFile.value = file
  localError.value = ''
}

function onFileChange(event: Event): void {
  acceptFile((event.target as HTMLInputElement).files?.[0])
}

function onDrop(event: DragEvent): void {
  dragging.value = false
  acceptFile(event.dataTransfer?.files?.[0])
}

function clearFile(): void {
  selectedFile.value = null
  localError.value = ''
  if (fileInput.value) {
    fileInput.value.value = ''
  }
}

function toggleKp(kpId: number): void {
  const index = selectedKps.value.indexOf(kpId)
  if (index >= 0) {
    selectedKps.value.splice(index, 1)
  } else {
    selectedKps.value.push(kpId)
  }
}

function submit(): void {
  localError.value = ''
  if (!resourceCode.value.trim()) {
    localError.value = '请填写案例编码。'
    return
  }
  if (!selectedFile.value) {
    localError.value = '请选择要上传的案例文件。'
    return
  }
  emit('submit', {
    file: selectedFile.value,
    resourceCode: resourceCode.value.trim(),
    title: title.value.trim() || undefined,
    kpIds: [...selectedKps.value]
  })
}
</script>

<template>
  <teleport to="body">
    <Transition name="palette">
      <div v-if="open" class="modal-mask" @click.self="emit('close')">
        <div class="modal modal-case-upload" role="dialog" aria-modal="true" aria-labelledby="case-upload-title">
          <header class="modal-head">
            <div>
              <p class="modal-kicker">CASE LIBRARY / UPLOAD</p>
              <h3 id="case-upload-title">上传案例</h3>
            </div>
            <button class="modal-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
          </header>

          <div class="modal-body">
            <p class="muted upload-intro">
              同一编码、同样内容重复上传会返回既有版本。文件上限 5MB，支持拖拽。
            </p>

            <div class="upload-grid">
              <label>
                <span>案例编码 <span class="required">*</span></span>
                <input v-model="resourceCode" placeholder="如 CASE-JAVA-001" autocomplete="off" />
              </label>
              <label>
                <span>标题</span>
                <input v-model="title" placeholder="如 订单服务的接口幂等改造" autocomplete="off" />
              </label>
            </div>

            <div class="field-block">
              <div class="field-label">
                <span>关联知识点</span>
                <span class="muted">{{ selectedKps.length ? `已选 ${selectedKps.length} 个` : '可多选' }}</span>
              </div>
              <p v-if="loading" class="muted field-hint">正在加载知识点…</p>
              <p v-else-if="knowledgePoints.length === 0" class="muted field-hint">暂无可选知识点。</p>
              <div v-else class="kp-picker">
                <label v-for="kp in knowledgePoints" :key="kp.id" class="kp-option">
                  <input
                    type="checkbox"
                    :checked="selectedKps.includes(kp.id)"
                    @change="toggleKp(kp.id)"
                  />
                  <span class="mono">{{ kp.kpCode }}</span>
                  <span>{{ kp.kpName }}</span>
                </label>
              </div>
            </div>

            <div class="field-block">
              <div class="field-label">
                <span>案例文件 <span class="required">*</span></span>
                <span class="muted">≤ 5MB</span>
              </div>
              <div
                class="dropzone"
                :class="{ 'is-dragging': dragging, 'has-file': selectedFile }"
                role="button"
                tabindex="0"
                @click="chooseFile"
                @keydown.enter.prevent="chooseFile"
                @dragover.prevent="dragging = true"
                @dragleave.prevent="dragging = false"
                @drop.prevent="onDrop"
              >
                <input ref="fileInput" class="file-input" type="file" @change="onFileChange" />
                <template v-if="selectedFile">
                  <div class="file-row">
                    <div>
                      <strong>{{ selectedFile.name }}</strong>
                      <span class="muted"> · {{ selectedSize }}</span>
                    </div>
                    <button class="button button-ghost button-sm" type="button" @click.stop="clearFile">
                      移除
                    </button>
                  </div>
                </template>
                <template v-else>
                  <div class="dropzone-title">拖入文件，或点击选择</div>
                  <div class="muted dropzone-hint">支持任意格式，单个文件不超过 5MB</div>
                </template>
              </div>
            </div>

            <p v-if="localError" class="error-state" role="alert">{{ localError }}</p>
            <p v-else-if="error" class="error-state" role="alert">{{ error }}</p>
          </div>

          <footer class="modal-actions">
            <button class="button button-ghost" type="button" :disabled="uploading" @click="emit('close')">
              取消
            </button>
            <button class="button" type="button" :disabled="uploading" @click="submit">
              {{ uploading ? '上传中…' : '上传案例' }}
            </button>
          </footer>
        </div>
      </div>
    </Transition>
  </teleport>
</template>

<style scoped>
.modal-case-upload {
  width: min(680px, 94vw);
}

.upload-intro {
  margin: 0 0 14px;
}

.upload-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.upload-grid label {
  display: flex;
  flex-direction: column;
  gap: 6px;
  color: var(--fg);
  font-size: 13px;
  font-weight: 600;
}

.upload-grid input {
  width: 100%;
}

.field-block {
  margin-top: 14px;
}

.field-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 6px;
  color: var(--fg);
  font-size: 13px;
  font-weight: 600;
}

.field-hint {
  margin: 0;
}

.required {
  color: var(--danger, #d92d20);
}

.kp-picker {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 2px 12px;
  max-height: 180px;
  overflow-y: auto;
  padding: 6px 12px;
  border: 1px solid var(--line, #e4e7ec);
  border-radius: 8px;
}

.kp-option {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  padding: 7px 0;
  cursor: pointer;
}

.kp-option span:last-child {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dropzone {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 92px;
  padding: 14px 16px;
  border: 1px dashed var(--line-strong, #cfd5df);
  border-radius: 10px;
  background: #fafbfc;
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease;
}

.dropzone:hover,
.dropzone.is-dragging {
  border-color: var(--accent, #2563eb);
  background: #f5f8ff;
}

.dropzone.has-file {
  justify-content: stretch;
  border-style: solid;
  background: #fff;
}

.file-input {
  display: none;
}

.file-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  width: 100%;
  min-width: 0;
}

.file-row strong {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dropzone-title {
  color: var(--fg);
  font-size: 14px;
  font-weight: 600;
}

.dropzone-hint {
  margin-top: 4px;
  font-size: 12px;
}

.button-sm {
  padding: 4px 10px;
  font-size: 12px;
}

@media (max-width: 640px) {
  .upload-grid,
  .kp-picker {
    grid-template-columns: 1fr;
  }
}
</style>
