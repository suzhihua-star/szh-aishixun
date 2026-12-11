<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { KnowledgePointView, SkillView } from '../types/api'

const props = defineProps<{
  open: boolean
  kp: KnowledgePointView | null
  skills: SkillView[]
  submitting: boolean
}>()

const emit = defineEmits<{
  close: []
  submit: [skillIds: number[]]
}>()

const selected = ref<number[]>([])
const keyword = ref('')

watch(
  () => props.open,
  (open) => {
    if (open) {
      selected.value = [...(props.kp?.skillIds ?? [])]
      keyword.value = ''
    }
  }
)

const filteredSkills = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  if (!text) {
    return props.skills
  }
  return props.skills.filter(
    (skill) =>
      skill.skillCode.toLowerCase().includes(text) ||
      skill.skillName.toLowerCase().includes(text)
  )
})

function toggle(skillId: number): void {
  const index = selected.value.indexOf(skillId)
  if (index >= 0) {
    selected.value.splice(index, 1)
  } else {
    selected.value.push(skillId)
  }
}
</script>

<template>
  <teleport to="body">
    <Transition name="palette">
      <div v-if="open" class="modal-mask" @click.self="emit('close')">
        <div class="modal modal-skill-map" role="dialog" aria-modal="true" aria-labelledby="skill-map-title">
          <header class="modal-head">
            <div>
              <p class="modal-kicker">CURRICULUM / SKILL MAPPING</p>
              <h3 id="skill-map-title">关联技能</h3>
            </div>
            <button class="modal-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
          </header>

          <div class="modal-body">
            <p class="muted">
              <span class="mono">{{ kp?.kpCode }}</span> · {{ kp?.kpName }}。
              勾选后写入「技能 ↔ 知识点」映射，课程未覆盖时会出现在缺口里。
            </p>
            <input v-model="keyword" class="skill-search" placeholder="按编码或名称筛选技能" />
            <p v-if="filteredSkills.length === 0" class="empty">没有匹配的 ACTIVE 技能。</p>
            <div v-else class="skill-list">
              <label v-for="skill in filteredSkills" :key="skill.id" class="skill-option">
                <input
                  type="checkbox"
                  :checked="selected.includes(skill.id)"
                  @change="toggle(skill.id)"
                />
                <span class="mono">{{ skill.skillCode }}</span>
                <span>{{ skill.skillName }}</span>
              </label>
            </div>
          </div>

          <footer class="modal-actions">
            <button class="button button-ghost" type="button" :disabled="submitting" @click="emit('close')">
              取消
            </button>
            <button class="button" type="button" :disabled="submitting" @click="emit('submit', [...selected])">
              {{ submitting ? '正在保存…' : `保存关联（${selected.length}）` }}
            </button>
          </footer>
        </div>
      </div>
    </Transition>
  </teleport>
</template>

<style scoped>
.modal-skill-map {
  width: min(560px, 94vw);
}

.modal-skill-map .modal-body {
  max-height: calc(92vh - 132px);
  overflow-y: auto;
}

.skill-search {
  width: 100%;
  margin: 8px 0;
}

.skill-list {
  max-height: 320px;
  overflow: auto;
  border: 1px solid var(--line, #e4e7ec);
  border-radius: 8px;
  padding: 6px 12px;
}

.skill-option {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 0;
  cursor: pointer;
}

.skill-option + .skill-option {
  border-top: 1px dashed var(--line, #e4e7ec);
}
</style>
