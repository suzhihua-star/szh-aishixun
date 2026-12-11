<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { RouterLink, useRoute } from 'vue-router'
import EvidencePanel from '../components/EvidencePanel.vue'
import { useProposalStore } from '../stores/proposal'
import type { ProposalProject } from '../types/api'

const store = useProposalStore()
const route = useRoute()
const { current, evidence, projects, loadingDetail, submitting, error, notice } = storeToRefs(store)
const comment = ref('')
const editingProject = ref<ProposalProject | null>(null)
const projectError = ref('')
const projectDraft = ref({
  itemName: '',
  description: '',
  deliverable: '',
  ownerIdText: '',
  dueDate: '',
  status: 'PLANNED'
})

const id = computed(() => Number(route.params.id))

onMounted(() => {
  void store.loadDetail(id.value)
})

watch(id, (value) => {
  if (value) {
    void store.loadDetail(value)
  }
})

async function submit(): Promise<void> {
  await store.submit(id.value)
}

async function review(decision: 'APPROVE' | 'REJECT' | 'OBSERVE'): Promise<void> {
  await store.review(id.value, decision, comment.value.trim() || undefined)
  comment.value = ''
}

function startEdit(item: ProposalProject): void {
  editingProject.value = item
  projectError.value = ''
  projectDraft.value = {
    itemName: item.itemName,
    description: item.description ?? '',
    deliverable: item.deliverable ?? '',
    ownerIdText: item.ownerId == null ? '' : String(item.ownerId),
    dueDate: item.dueDate ?? '',
    status: item.status
  }
}

function cancelEdit(): void {
  editingProject.value = null
  projectError.value = ''
}

async function saveProject(): Promise<void> {
  if (!editingProject.value) {
    return
  }
  const itemName = projectDraft.value.itemName.trim()
  if (!itemName) {
    projectError.value = '项目名称不能为空'
    return
  }
  const ownerText = projectDraft.value.ownerIdText.trim()
  const ownerId = ownerText ? Number(ownerText) : null
  if (ownerId != null && (!Number.isInteger(ownerId) || ownerId <= 0)) {
    projectError.value = '负责人必须是正整数用户 ID'
    return
  }
  projectError.value = ''
  await store.updateProject(id.value, editingProject.value.id, {
    itemName,
    description: projectDraft.value.description.trim() || null,
    deliverable: projectDraft.value.deliverable.trim() || null,
    ownerId,
    dueDate: projectDraft.value.dueDate || null,
    status: projectDraft.value.status
  })
  if (!store.error) {
    editingProject.value = null
  }
}
</script>

<template>
  <section>
    <header class="page-head">
      <h1>建议详情</h1>
      <p><RouterLink to="/proposals">← 返回年度建议</RouterLink></p>
    </header>

    <p v-if="error" class="error-state" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <p v-if="loadingDetail" class="muted">正在加载…</p>

    <template v-if="current">
      <div class="card">
        <div class="toolbar">
          <h2>{{ current.title }}</h2>
          <span class="badge">{{ current.proposalType }}</span>
          <span class="badge">{{ current.reviewStatus }}</span>
          <span class="badge">{{ current.evidenceStatus === 'SUFFICIENT' ? '依据充分' : '依据不足' }}</span>
        </div>
        <p class="mono muted">{{ current.proposalNo }} · 学年 {{ current.academicYear }} · v{{ current.versionNo }}</p>
        <p>{{ current.content }}</p>
        <p v-if="current.rationale" class="muted">理由：{{ current.rationale }}</p>

        <div class="toolbar">
          <button
            v-if="current.reviewStatus === 'DRAFT'"
            class="button"
            type="button"
            :disabled="submitting"
            @click="submit"
          >
            {{ submitting ? '提交中…' : '提交评审' }}
          </button>
          <template v-if="current.reviewStatus === 'SUBMITTED'">
            <input v-model="comment" placeholder="评审意见（可选）" />
            <button class="button" type="button" :disabled="submitting" @click="review('APPROVE')">通过</button>
            <button class="button button-ghost" type="button" :disabled="submitting" @click="review('REJECT')">驳回</button>
            <button class="button button-ghost" type="button" :disabled="submitting" @click="review('OBSERVE')">观察</button>
          </template>
        </div>
      </div>

      <EvidencePanel :items="evidence" />

      <div class="card">
        <h2>配套项目（{{ projects.length }}）</h2>
        <table v-if="projects.length" class="table">
          <thead>
            <tr>
              <th>项目</th>
              <th>说明</th>
              <th>交付物</th>
              <th>负责人</th>
              <th>截止日期</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in projects" :key="item.id">
              <td>{{ item.itemName }}</td>
              <td>{{ item.description || '—' }}</td>
              <td>{{ item.deliverable || '—' }}</td>
              <td>{{ item.ownerId == null ? '未指定' : `#${item.ownerId}` }}</td>
              <td>{{ item.dueDate || '—' }}</td>
              <td><span class="badge">{{ item.status }}</span></td>
              <td><button class="button button-ghost" type="button" @click="startEdit(item)">编辑</button></td>
            </tr>
          </tbody>
        </table>
        <p v-else class="empty">这条建议没有配套项目；「新增项目」类建议应至少有一项。</p>

        <div v-if="editingProject" class="card">
          <h3>编辑配套项目</h3>
          <div class="form-grid">
            <label>项目名称<input v-model.trim="projectDraft.itemName" /></label>
            <label>负责人用户 ID<input v-model.trim="projectDraft.ownerIdText" inputmode="numeric" placeholder="如 9" /></label>
            <label>截止日期<input v-model="projectDraft.dueDate" type="date" /></label>
            <label>执行状态
              <select v-model="projectDraft.status">
                <option value="PLANNED">PLANNED</option>
                <option value="IN_PROGRESS">IN_PROGRESS</option>
                <option value="DONE">DONE</option>
                <option value="CANCELLED">CANCELLED</option>
              </select>
            </label>
            <label>说明<input v-model="projectDraft.description" /></label>
            <label>交付物<input v-model="projectDraft.deliverable" /></label>
          </div>
          <p v-if="projectError" class="error-state" role="alert">{{ projectError }}</p>
          <div class="toolbar">
            <button class="button" type="button" :disabled="submitting" @click="saveProject">
              {{ submitting ? '保存中…' : '保存项目' }}
            </button>
            <button class="button button-ghost" type="button" :disabled="submitting" @click="cancelEdit">取消</button>
          </div>
        </div>
      </div>
    </template>
  </section>
</template>
