<template>
  <section>
    <h2>人才需求预测</h2>
    <p class="muted">输出数值、区间与方法说明；样本不足时只给趋势参考（AC-13 / INV-03）。</p>
    <form class="card" @submit.prevent="load">
      <label>预测快照 ID<input v-model.number="snapshotId" type="number" min="1" required /></label>
      <button class="button">加载</button>
    </form>

    <p v-if="store.error" class="error">{{ store.error }}</p>
    <p v-if="store.loading" class="muted">加载中…</p>

    <div v-if="store.snapshot" class="card">
      <p>模型 #{{ store.snapshot.modelId }} ｜ 状态 {{ store.snapshot.status }} ｜ 样本 {{ store.snapshot.sampleSize }} ｜ 预测期 {{ store.snapshot.horizonYears }} 年</p>
      <p v-if="!store.hasInterval" class="warning">部分实体样本不足：仅展示趋势，不给出数值承诺。</p>
      <table class="table">
        <thead><tr><th>对象</th><th>区域</th><th>年份</th><th>预测</th><th>方法</th></tr></thead>
        <tbody>
          <tr v-for="(row, index) in store.results" :key="index">
            <td>{{ row.entityType }} #{{ row.entityId }}</td>
            <td>{{ row.regionCode }}</td>
            <td>{{ row.forecastYear }}</td>
            <td>{{ store.label(row) }}</td>
            <td class="muted">{{ row.methodNote }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useForecastStore } from '../stores/forecast'

const store = useForecastStore()
const snapshotId = ref<number>(1)

function load(): void {
  store.load(snapshotId.value)
}
</script>
