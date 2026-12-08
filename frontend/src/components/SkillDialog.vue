<template>
  <teleport to="body">
    <Transition name="palette">
      <div v-if="open" class="modal-mask" @click.self="emit('close')">
        <div class="modal" role="dialog" aria-modal="true">
          <header class="modal-head">
            <div>
              <p class="modal-kicker">{{ kicker }}</p>
              <h3>{{ title }}</h3>
            </div>
            <button class="modal-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
          </header>

          <div class="modal-body">
            <p class="muted">{{ hint }}</p>
            <label v-if="mode !== 'merge'" class="field">
              <span>{{ mode === 'rename' ? '新的标准名' : '别名' }}</span>
              <input
                ref="inputEl"
                v-model="value"
                class="input"
                :placeholder="mode === 'rename' ? '例如：Java 开发' : '例如：JAVA、JavaSE'"
                @keydown.enter.prevent="submit"
              />
            </label>
            <label v-else class="field">
              <span>合并到</span>
              <select v-model.number="targetId" class="input">
                <option :value="0" disabled>选择目标技能</option>
                <option v-for="item in candidates" :key="item.id" :value="item.id">
                  {{ item.skillName }}（{{ item.skillCode }}）
                </option>
              </select>
            </label>
            <p v-if="error" class="error">{{ error }}</p>
          </div>

          <footer class="modal-actions">
            <button class="button button-ghost" type="button" @click="emit('close')">取消</button>
            <button class="button" type="button" :disabled="saving" @click="submit">
              {{ saving ? '提交中…' : confirmText }}
            </button>
          </footer>
        </div>
      </div>
    </Transition>
  </teleport>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import type { SkillView } from '../types/api'

const props = defineProps<{
  open: boolean
  mode: 'rename' | 'alias' | 'merge'
  skill: SkillView | null
  candidates: SkillView[]
  saving: boolean
}>()

const emit = defineEmits<{
  (event: 'close'): void
  (event: 'submit', payload: { mode: 'rename' | 'alias' | 'merge'; value: string; targetId: number }): void
}>()

const value = ref('')
const targetId = ref(0)
const error = ref('')
const inputEl = ref<HTMLInputElement | null>(null)

const title = computed(() => {
  if (props.mode === 'rename') return '修正技能名称'
  if (props.mode === 'alias') return '添加同义别名'
  return '合并技能标签'
})

const kicker = computed(() => (props.skill ? `${props.skill.skillCode} · ${props.skill.skillName}` : ''))

const hint = computed(() => {
  if (props.mode === 'rename') return '更名会写入版本记录，并把关联统计标记为需要重算。'
  if (props.mode === 'alias') return '别名用于归一化导入文本，不改变已入库数据。'
  return '合并会迁移岗位引用、保留源技能名作为别名，并生成 MERGE 版本记录。'
})

const confirmText = computed(() => (props.mode === 'merge' ? '确认合并' : '提交'))

watch(
  () => props.open,
  async (open) => {
    if (!open) return
    error.value = ''
    value.value = props.mode === 'rename' ? props.skill?.skillName ?? '' : ''
    targetId.value = 0
    await nextTick()
    inputEl.value?.focus()
  }
)

function submit(): void {
  error.value = ''
  if (props.mode === 'merge') {
    if (!targetId.value) {
      error.value = '请选择合并目标'
      return
    }
    emit('submit', { mode: 'merge', value: '', targetId: targetId.value })
    return
  }
  const text = value.value.trim()
  if (!text) {
    error.value = '内容不能为空'
    return
  }
  if (props.mode === 'rename' && text === props.skill?.skillName) {
    error.value = '名称没有变化'
    return
  }
  emit('submit', { mode: props.mode, value: text, targetId: 0 })
}
</script>
