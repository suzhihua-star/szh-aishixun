<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { CreateKnowledgePointPayload, SkillView } from '../types/api'

const props = defineProps<{
  open: boolean
  skills: SkillView[]
  submitting: boolean
}>()

const emit = defineEmits<{
  close: []
  submit: [payload: CreateKnowledgePointPayload]
}>()

const KP_TYPES = [
  { value: 'KNOWLEDGE', label: '知识' },
  { value: 'SKILL', label: '技能' },
  { value: 'TOOL', label: '工具' },
  { value: 'ENGINEERING', label: '工程实践' }
]
const STAGES = [
  { value: 'REQUIREMENT', label: '需求' },
  { value: 'DESIGN', label: '设计' },
  { value: 'CODING', label: '编码' },
  { value: 'TESTING', label: '测试' },
  { value: 'DEPLOY', label: '部署' },
  { value: 'MAINTENANCE', label: '运维' }
]
const DIFFICULTIES = [
  { value: 'BASIC', label: '基础' },
  { value: 'INTERMEDIATE', label: '进阶' },
  { value: 'ADVANCED', label: '高级' }
]

const kpCode = ref('')
const kpName = ref('')
const kpType = ref('KNOWLEDGE')
const stage = ref('CODING')
const difficulty = ref('BASIC')
const description = ref('')
const selectedSkillIds = ref<number[]>([])
const skillKeyword = ref('')
const validationError = ref('')

watch(
  () => props.open,
  (open) => {
    if (!open) {
      return
    }
    kpCode.value = ''
    kpName.value = ''
    kpType.value = 'KNOWLEDGE'
    stage.value = 'CODING'
    difficulty.value = 'BASIC'
    description.value = ''
    selectedSkillIds.value = []
    skillKeyword.value = ''
    validationError.value = ''
  }
)

const filteredSkills = computed(() => {
  const keyword = skillKeyword.value.trim().toLowerCase()
  if (!keyword) {
    return props.skills
  }
  return props.skills.filter(
    (skill) =>
      skill.skillCode.toLowerCase().includes(keyword) ||
      skill.skillName.toLowerCase().includes(keyword)
  )
})

function toggleSkill(skillId: number): void {
  const index = selectedSkillIds.value.indexOf(skillId)
  if (index >= 0) {
    selectedSkillIds.value.splice(index, 1)
  } else {
    selectedSkillIds.value.push(skillId)
  }
}

function onSubmit(): void {
  const code = kpCode.value.trim().toUpperCase()
  const name = kpName.value.trim()
  if (!code) {
    validationError.value = '请填写知识点编码'
    return
  }
  if (!/^[A-Za-z0-9][A-Za-z0-9-]{1,31}$/.test(code)) {
    validationError.value = '编码需为 2–32 位字母、数字或短横线，例如 KP-REACT'
    return
  }
  if (!name) {
    validationError.value = '请填写知识点名称'
    return
  }
  if (name.length > 200) {
    validationError.value = '名称不能超过 200 字'
    return
  }
  if (description.value.trim().length > 500) {
    validationError.value = '说明不能超过 500 字'
    return
  }
  validationError.value = ''
  emit('submit', {
    kpCode: code,
    kpName: name,
    kpType: kpType.value,
    stage: stage.value,
    difficulty: difficulty.value,
    description: description.value.trim() || undefined,
    skillIds: [...selectedSkillIds.value]
  })
}
</script>

<template>
  <teleport to="body">
    <Transition name="palette">
      <div v-if="open" class="modal-mask" @click.self="emit('close')">
        <div class="modal modal-kp-create" role="dialog" aria-modal="true" aria-labelledby="kp-create-title">
          <header class="modal-head">
            <div>
              <p class="modal-kicker">CURRICULUM / KNOWLEDGE POINT</p>
              <h3 id="kp-create-title">新增知识点</h3>
            </div>
            <button class="modal-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
          </header>

          <div class="modal-body">
            <p class="muted">
              新增后立即可用于课程覆盖、案例上传与技能关联；如勾选技能，会同步写入「技能 ↔ 知识点」映射。
            </p>

            <div class="form-grid">
              <label>
                <span>编码 <span class="required">*</span></span>
                <input
                  v-model="kpCode"
                  maxlength="32"
                  placeholder="例如 KP-REACT"
                  @input="kpCode = kpCode.toUpperCase()"
                />
              </label>
              <label>
                <span>名称 <span class="required">*</span></span>
                <input v-model="kpName" maxlength="200" placeholder="例如 React 组件状态管理" />
              </label>
              <label>
                类型
                <select v-model="kpType">
                  <option v-for="item in KP_TYPES" :key="item.value" :value="item.value">
                    {{ item.label }}
                  </option>
                </select>
              </label>
              <label>
                软件工程阶段
                <select v-model="stage">
                  <option v-for="item in STAGES" :key="item.value" :value="item.value">
                    {{ item.label }}
                  </option>
                </select>
              </label>
              <label>
                难度
                <select v-model="difficulty">
                  <option v-for="item in DIFFICULTIES" :key="item.value" :value="item.value">
                    {{ item.label }}
                  </option>
                </select>
              </label>
              <label class="span-2">
                说明
                <textarea v-model="description" maxlength="500" rows="3" placeholder="可选，最多 500 字" />
              </label>
            </div>

            <fieldset class="skill-picker">
              <legend>关联岗位技能（可选）</legend>
              <input v-model="skillKeyword" class="skill-search" placeholder="按编码或名称筛选技能" />
              <p v-if="filteredSkills.length === 0" class="muted">没有匹配的技能。</p>
              <div v-else class="skill-list">
                <label v-for="skill in filteredSkills" :key="skill.id" class="skill-option">
                  <input
                    type="checkbox"
                    :checked="selectedSkillIds.includes(skill.id)"
                    @change="toggleSkill(skill.id)"
                  />
                  <span class="mono">{{ skill.skillCode }}</span>
                  <span>{{ skill.skillName }}</span>
                </label>
              </div>
            </fieldset>

            <p v-if="validationError" class="error-state" role="alert">{{ validationError }}</p>
          </div>

          <footer class="modal-actions">
            <button class="button button-ghost" type="button" :disabled="submitting" @click="emit('close')">
              取消
            </button>
            <button class="button" type="button" :disabled="submitting" @click="onSubmit">
              {{ submitting ? '正在新增…' : '新增知识点' }}
            </button>
          </footer>
        </div>
      </div>
    </Transition>
  </teleport>
</template>

<style scoped>
.modal-kp-create {
  width: min(720px, 94vw);
}

.modal-kp-create .modal-body {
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
.form-grid select,
.form-grid textarea {
  font-weight: 400;
}

.span-2 {
  grid-column: span 2;
}

.required {
  color: #b42318;
}

.skill-picker {
  margin-top: 16px;
  border: 1px solid var(--line, #e4e7ec);
  border-radius: 8px;
  padding: 12px;
}

.skill-search {
  width: 100%;
  margin: 6px 0 8px;
}

.skill-list {
  max-height: 220px;
  overflow: auto;
}

.skill-option {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 5px 0;
  cursor: pointer;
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
