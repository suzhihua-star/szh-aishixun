<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { storeToRefs } from 'pinia'
import CreateKnowledgePointDialog from '../components/CreateKnowledgePointDialog.vue'
import SkillMappingDialog from '../components/SkillMappingDialog.vue'
import { useAuthStore } from '../stores/auth'
import { useCurriculumStore } from '../stores/curriculum'
import type {
  CreateKnowledgePointPayload,
  KnowledgePointView
} from '../types/api'

const KP_TYPE_LABELS: Record<string, string> = {
  KNOWLEDGE: '知识',
  SKILL: '技能',
  TOOL: '工具',
  ENGINEERING: '工程实践'
}
const STAGE_LABELS: Record<string, string> = {
  REQUIREMENT: '需求',
  DESIGN: '设计',
  CODING: '编码',
  TESTING: '测试',
  DEPLOY: '部署',
  MAINTENANCE: '运维'
}
const DIFFICULTY_LABELS: Record<string, string> = {
  BASIC: '基础',
  INTERMEDIATE: '进阶',
  ADVANCED: '高级'
}
/** 与后端 RoleGuard 保持一致：只有这三类角色可写目录与映射。 */
const WRITABLE_ROLES = ['SYSTEM_ADMIN', 'MAJOR_LEAD', 'TEACHER']

const store = useCurriculumStore()
const auth = useAuthStore()
const {
  knowledgePoints,
  skills,
  kpKeyword,
  loadingKnowledgePoints,
  creatingKp,
  error,
  notice
} = storeToRefs(store)

const showCreate = ref(false)
const activeKp = ref<KnowledgePointView | null>(null)
const savingMapping = ref(false)

const canManage = computed(() => auth.roles.some((role) => WRITABLE_ROLES.includes(role)))
const skillNameById = computed(() => {
  const map = new Map<number, string>()
  for (const skill of skills.value) {
    map.set(skill.id, `${skill.skillCode} ${skill.skillName}`)
  }
  return map
})

onMounted(() => {
  void store.loadKnowledgePoints()
  void store.loadSkills()
})

function labelOf(map: Record<string, string>, value?: string | null): string {
  if (!value) {
    return '—'
  }
  return map[value] ?? value
}

function skillLabels(kp: KnowledgePointView): string[] {
  return (kp.skillIds ?? []).map((id) => skillNameById.value.get(id) ?? `技能 #${id}`)
}

function openCreate(): void {
  if (skills.value.length === 0) {
    void store.loadSkills()
  }
  showCreate.value = true
}

async function onCreate(payload: CreateKnowledgePointPayload): Promise<void> {
  const created = await store.createKnowledgePoint(payload)
  if (created) {
    showCreate.value = false
  }
}

function openMapping(kp: KnowledgePointView): void {
  if (skills.value.length === 0) {
    void store.loadSkills()
  }
  activeKp.value = kp
}

async function onSaveMapping(skillIds: number[]): Promise<void> {
  if (!activeKp.value) {
    return
  }
  savingMapping.value = true
  try {
    const ok = await store.saveSkillMappings(activeKp.value.id, skillIds)
    if (ok) {
      activeKp.value = null
    }
  } finally {
    savingMapping.value = false
  }
}
</script>

<template>
  <section>
    <header class="page-head">
      <h1>知识点</h1>
      <p>
        知识点目录是整个教学链路的公共词典：新增后可被课程增设、补充覆盖、案例上传与技能映射直接引用（AC-29）。
      </p>
    </header>

    <div class="card">
      <div class="toolbar">
        <label class="field-inline">
          检索
          <input
            v-model="kpKeyword"
            maxlength="64"
            placeholder="编码或名称"
            @keyup.enter="store.loadKnowledgePoints(kpKeyword)"
          />
        </label>
        <button class="button button-ghost" type="button" :disabled="loadingKnowledgePoints" @click="store.loadKnowledgePoints(kpKeyword)">
          {{ loadingKnowledgePoints ? '查询中…' : '查询' }}
        </button>
        <button v-if="canManage" class="button" type="button" @click="openCreate">新增知识点</button>
        <span class="badge">共 {{ knowledgePoints.length }} 个</span>
        <span v-if="!canManage" class="muted">当前角色只读；系统管理员、专业负责人、教师可维护。</span>
      </div>
    </div>

    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <p v-if="error" class="error-state" role="alert">{{ error }}</p>
    <p v-else-if="loadingKnowledgePoints && knowledgePoints.length === 0" class="muted">正在加载知识点…</p>

    <div class="card">
      <table v-if="knowledgePoints.length" class="table">
        <thead>
          <tr>
            <th>编码</th>
            <th>名称</th>
            <th>类型</th>
            <th>阶段</th>
            <th>难度</th>
            <th>关联技能</th>
            <th v-if="canManage">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="kp in knowledgePoints" :key="kp.id">
            <td class="mono">{{ kp.kpCode }}</td>
            <td>
              <div>{{ kp.kpName }}</div>
              <p v-if="kp.description" class="muted kp-desc">{{ kp.description }}</p>
            </td>
            <td><span class="badge">{{ labelOf(KP_TYPE_LABELS, kp.kpType) }}</span></td>
            <td>{{ labelOf(STAGE_LABELS, kp.stage) }}</td>
            <td><span class="badge">{{ labelOf(DIFFICULTY_LABELS, kp.difficulty) }}</span></td>
            <td>
              <template v-if="skillLabels(kp).length">
                <span v-for="name in skillLabels(kp)" :key="name" class="badge skill-badge">{{ name }}</span>
              </template>
              <span v-else class="muted">未关联</span>
            </td>
            <td v-if="canManage">
              <button class="button button-ghost" type="button" @click="openMapping(kp)">
                关联技能
              </button>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-else class="empty">
        没有匹配的知识点。可调整关键词，或由系统管理员 / 专业负责人 / 教师直接新增。
      </p>
    </div>

    <CreateKnowledgePointDialog
      :open="showCreate"
      :skills="skills"
      :submitting="creatingKp"
      @close="showCreate = false"
      @submit="onCreate"
    />

    <SkillMappingDialog
      :open="activeKp !== null"
      :kp="activeKp"
      :skills="skills"
      :submitting="savingMapping"
      @close="activeKp = null"
      @submit="onSaveMapping"
    />
  </section>
</template>

<style scoped>
.kp-desc {
  margin: 2px 0 0;
  font-size: 12px;
}

.skill-badge + .skill-badge {
  margin-left: 6px;
}
</style>
