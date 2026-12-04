<script setup lang="ts">
import { onMounted } from 'vue'
import { storeToRefs } from 'pinia'
import { RouterLink } from 'vue-router'
import { useProposalStore } from '../stores/proposal'

const store = useProposalStore()
const { year, items, loading, submitting, error, notice } = storeToRefs(store)

onMounted(() => {
  void store.load()
})

function onYearChange(event: Event): void {
  year.value = (event.target as HTMLInputElement).value
}
</script>

<template>
  <section>
    <header class="page-head">
      <h1>年度建议</h1>
      <p>每学年不少于 4 项专业调整建议（AC-18）；点开可看依据链、评审记录与配套项目。</p>
    </header>

    <div class="card">
      <div class="toolbar">
        <label class="field-inline">
          学年
          <input :value="year" placeholder="2025-2026" @change="onYearChange" />
        </label>
        <button class="button button-ghost" type="button" :disabled="loading" @click="store.load()">
          {{ loading ? '加载中…' : '查询' }}
        </button>
        <button class="button" type="button" :disabled="submitting" @click="store.generate()">
          {{ submitting ? '生成中…' : '生成本学年建议' }}
        </button>
        <span class="muted">生成要求已有 READY 统计快照与 PUBLISHED 预测结果</span>
      </div>
    </div>

    <p v-if="error" class="error-state" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>

    <div class="card">
      <h2>建议清单（{{ items.length }}）</h2>
      <table v-if="items.length" class="table">
        <thead>
          <tr>
            <th>编号</th>
            <th>类型</th>
            <th>标题</th>
            <th>依据</th>
            <th>评审状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.id">
            <td class="mono">{{ item.proposalNo }}</td>
            <td><span class="badge">{{ item.proposalType }}</span></td>
            <td>{{ item.title }}</td>
            <td>{{ item.evidenceStatus === 'SUFFICIENT' ? '充分' : '不足' }}</td>
            <td><span class="badge">{{ item.reviewStatus }}</span></td>
            <td>
              <RouterLink class="button button-ghost" :to="`/proposals/${item.id}`">查看</RouterLink>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-else class="empty">本学年还没有建议；可先确认统计快照与预测结果，再点「生成本学年建议」。</p>
    </div>
  </section>
</template>
