<script setup lang="ts">
import { ref, watch } from 'vue'
import type { CourseCreatePayload, KnowledgePointView } from '../types/api'

const props = defineProps<{
  open: boolean
  knowledgePoints: KnowledgePointView[]
  submitting: boolean
}>()

const emit = defineEmits<{
  close: []
  submit: [payload: CourseCreatePayload]
}>()

const courseCode = ref('')
const courseName = ref('')
const credit = ref<number | null>(null)
const hours = ref<number | null>(null)
const description = ref('')
const selectedKpIds = ref<number[]>([])
const validationError = ref('')

watch(
  () => props.open,
  (open) => {
    if (!open) {
      return
    }
    courseCode.value = ''
    courseName.value = ''
    credit.value = null
    hours.value = null
    description.value = ''
    selectedKpIds.value = []
    validationError.value = ''
  }
)

function toggleKp(kpId: number): void {
  const index = selectedKpIds.value.indexOf(kpId)
  if (index >= 0) {
    selectedKpIds.value.splice(index, 1)
  } else {
    selectedKpIds.value.push(kpId)
  }
}

function onSubmit(): void {
  const code = courseCode.value.trim().toUpperCase()
  const name = courseName.value.trim()
  if (!code) {
    validationError.value = '请填写课程号'
    return
  }
  if (!/^[A-Za-z][A-Za-z0-9-]{1,31}$/.test(code)) {
    validationError.value = '课程号应为字母开头、2–32 位字母/数字/连字符，例如 SE401'
    return
  }
  if (!name) {
    validationError.value = '请填写课程名称'
    return
  }
  validationError.value = ''
  const creditValue = credit.value === null || String(credit.value).trim() === ''
    ? null
    : Number(credit.value)
  const hoursValue = hours.value === null || String(hours.value).trim() === ''
    ? null
    : Number(hours.value)
  emit('submit', {
    courseCode: code,
    courseName: name,
    credit: creditValue,
    hours: hoursValue,
    description: description.value.trim() || null,
    kpIds: [...selectedKpIds.value]
  })
}
</script>

<template>
  <teleport to="body">
    <Transition name="palette">
      <div v-if="open" class="modal-mask" @click.self="emit('close')">
        <div class="modal modal-course" role="dialog" aria-modal="true" aria-labelledby="course-create-title">
          <header class="modal-head">
            <div>
              <p class="modal-kicker">CURRICULUM / COURSE</p>
              <h3 id="course-create-title">增设课程</h3>
            </div>
            <button class="modal-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
          </header>

          <div class="modal-body">
            <p class="muted">课程号唯一；可先勾选已覆盖的知识点，创建后立即进入覆盖视图。</p>

            <div class="form-grid">
              <label>
                <span>课程号 <span class="required">*</span></span>
                <input
                  v-model="courseCode"
                  maxlength="32"
                  placeholder="例如 SE401"
                  @input="courseCode = courseCode.toUpperCase()"
                />
              </label>
              <label>
                <span>课程名称 <span class="required">*</span></span>
                <input v-model="courseName" maxlength="200" placeholder="例如 软件测试" />
              </label>
              <label>
                学分
                <input v-model.number="credit" type="number" min="0" max="99.9" step="0.5" placeholder="可选" />
              </label>
              <label>
                学时
                <input v-model.number="hours" type="number" min="0" max="999" step="1" placeholder="可选" />
              </label>
              <label class="span-2">
                课程简介
                <textarea v-model="description" maxlength="1000" rows="3" placeholder="可选，最多 1000 字" />
              </label>
            </div>

            <fieldset class="kp-picker">
              <legend>初始覆盖知识点（可选）</legend>
              <p v-if="knowledgePoints.length === 0" class="muted">暂无可用知识点。</p>
              <label v-for="kp in knowledgePoints" :key="kp.id" class="kp-option">
                <input
                  type="checkbox"
                  :checked="selectedKpIds.includes(kp.id)"
                  @change="toggleKp(kp.id)"
                />
                <span class="mono">{{ kp.kpCode }}</span>
                <span>{{ kp.kpName }}</span>
              </label>
            </fieldset>

            <p v-if="validationError" class="error-state" role="alert">{{ validationError }}</p>
          </div>

          <footer class="modal-actions">
            <button class="button button-ghost" type="button" :disabled="submitting" @click="emit('close')">
              取消
            </button>
            <button class="button" type="button" :disabled="submitting" @click="onSubmit">
              {{ submitting ? '正在创建…' : '创建课程' }}
            </button>
          </footer>
        </div>
      </div>
    </Transition>
  </teleport>
</template>

<style scoped>
.modal-course {
  width: min(720px, 94vw);
}

.modal-course .modal-body {
  max-height: calc(92vh - 132px);
  overflow-y: auto;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  margin-top: 16px;
}

.form-grid label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-weight: 600;
}

.form-grid input,
.form-grid textarea {
  font-weight: 400;
}

.span-2 {
  grid-column: span 2;
}

.required {
  color: #b42318;
}

.kp-picker {
  margin-top: 16px;
  max-height: 260px;
  overflow: auto;
  border: 1px solid var(--border, #e5e7eb);
  border-radius: 8px;
  padding: 12px;
}

.kp-option {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 0;
}

@media (max-width: 720px) {
  .form-grid {
    grid-template-columns: 1fr;
  }

  .span-2 {
    grid-column: span 1;
  }
}
</style>
