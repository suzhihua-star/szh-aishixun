<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { RouterLink, useRoute } from 'vue-router'
import EvidencePanel from '../components/EvidencePanel.vue'
import { useProposalStore } from '../stores/proposal'

const store = useProposalStore()
const route = useRoute()
const { current, evidence, projects, loadingDetail, submitting, error, notice } = storeToRefs(store)
const comment = ref('')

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
              <th>状态</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(item, index) in projects" :key="index">
              <td>{{ item.itemName }}</td>
              <td>{{ item.description || '—' }}</td>
              <td>{{ item.deliverable || '—' }}</td>
              <td><span class="badge">{{ item.status }}</span></td>
            </tr>
          </tbody>
        </table>
        <p v-else class="empty">这条建议没有配套项目；「新增项目」类建议应至少有一项。</p>
      </div>
    </template>
  </section>
</template>
