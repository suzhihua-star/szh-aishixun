<script setup lang="ts">
import { ref, watch } from 'vue'
import type { KnowledgePointView } from '../types/api'

const props = defineProps<{
  open: boolean
  courseName: string
  options: KnowledgePointView[]
  submitting: boolean
  loading: boolean
}>()

const emit = defineEmits<{
  close: []
  submit: [kpIds: number[]]
}>()

const selected = ref<number[]>([])

watch(
  () => props.open,
  (open) => {
    if (open) {
      selected.value = []
    }
  }
)

function toggle(kpId: number): void {
  const index = selected.value.indexOf(kpId)
  if (index >= 0) {
    selected.value.splice(index, 1)
  } else {
    selected.value.push(kpId)
  }
}
</script>

<template>
  <teleport to="body">
    <Transition name="palette">
      <div v-if="open" class="modal-mask" @click.self="emit('close')">
        <div class="modal modal-kp-picker" role="dialog" aria-modal="true" aria-labelledby="kp-picker-title">
          <header class="modal-head">
            <div>
              <p class="modal-kicker">CURRICULUM / COVERAGE</p>
              <h3 id="kp-picker-title">补充知识点</h3>
            </div>
            <button class="modal-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
          </header>

          <div class="modal-body">
            <p class="muted">
              {{ courseName }} 当前未覆盖的知识点。补充后立即计入覆盖统计；重复提交不会改变已有覆盖程度。
            </p>
            <p v-if="loading" class="empty">正在加载知识点…</p>
            <p v-else-if="options.length === 0" class="empty">这门课程已覆盖全部可用知识点。</p>
            <div v-else class="kp-list">
              <label v-for="kp in options" :key="kp.id" class="kp-option">
                <input
                  type="checkbox"
                  :checked="selected.includes(kp.id)"
                  @change="toggle(kp.id)"
                />
                <span class="mono">{{ kp.kpCode }}</span>
                <span>{{ kp.kpName }}</span>
              </label>
            </div>
          </div>

          <footer class="modal-actions">
            <button class="button button-ghost" type="button" :disabled="submitting" @click="emit('close')">
              取消
            </button>
            <button
              class="button"
              type="button"
              :disabled="submitting || loading || selected.length === 0"
              @click="emit('submit', [...selected])"
            >
              {{ submitting ? '正在补充…' : `补充 ${selected.length} 个知识点` }}
            </button>
          </footer>
        </div>
      </div>
    </Transition>
  </teleport>
</template>

<style scoped>
.modal-kp-picker {
  width: min(560px, 94vw);
}

.modal-kp-picker .modal-body {
  max-height: calc(92vh - 132px);
  overflow-y: auto;
}

.kp-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin-top: 8px;
  border: 1px solid var(--line, #e4e7ec);
  border-radius: 8px;
  padding: 6px 12px;
}

.kp-option {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 0;
  cursor: pointer;
}

.kp-option + .kp-option {
  border-top: 1px dashed var(--line, #e4e7ec);
}
</style>
