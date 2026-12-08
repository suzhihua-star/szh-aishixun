<template>
  <section>
    <h2>人才需求预测</h2>
    <p class="muted">输出数值、预测区间与方法说明；样本不足时只给趋势参考（AC-13 / AC-14 / INV-03）。</p>

    <form class="card form-grid" @submit.prevent="askConfirm">
      <label>对象类型
        <select v-model="form.entityType">
          <option value="SKILL">技能</option>
          <option value="JOB">岗位</option>
        </select>
      </label>
      <label>对象 ID<input v-model.number="form.entityId" type="number" min="1" required /></label>
      <label>区域<input v-model.trim="form.regionCode" placeholder="江苏/南京" required /></label>
      <label>预测年限
        <select v-model.number="form.horizonYears">
          <option :value="1">1 年</option>
          <option :value="2">2 年</option>
        </select>
      </label>
      <label>模型编码<input v-model.trim="form.modelCode" placeholder="LINEAR" required /></label>
      <label>模型版本<input v-model.trim="form.modelVersion" placeholder="v1" required /></label>
      <label>数据截止<input v-model="form.dataCutoff" type="date" required /></label>
      <div class="form-actions"><button class="button" :disabled="store.loading">发起预测</button></div>
    </form>

    <div v-if="pending" class="card confirm-box">
      <p>确认发布？对象 {{ form.entityType }} #{{ form.entityId }}，区域 {{ form.regionCode }}，{{ form.horizonYears }} 年，模型 {{ form.modelCode }}/{{ form.modelVersion }}。</p>
      <p class="note">发布后会绑定模型版本与输入快照，可被复算（INV-03）。</p>
      <div class="form-actions">
        <button class="button" :disabled="store.loading" @click="confirmPublish">确认发布</button>
        <button class="button ghost" @click="pending = false">取消</button>
      </div>
    </div>

    <form class="card form-inline" @submit.prevent="loadById">
      <label>按快照 ID 加载<input v-model.number="snapshotId" type="number" min="1" required /></label>
      <button class="button" :disabled="store.loading">加载</button>
    </form>

    <p v-if="store.error" class="error">{{ store.error }}</p>
    <p v-if="store.loading" class="muted">处理中…</p>

    <template v-if="store.snapshot">
      <div class="card">
        <h3>快照 {{ store.snapshot.snapshotNo }}</h3>
        <p class="note">状态 {{ store.snapshot.status }} ｜ 样本 {{ store.snapshot.rowCount }} ｜ 预测 {{ store.snapshot.horizonYears }} 年 ｜ 模型 {{ store.snapshot.modelVersion || '—' }}</p>
        <p v-if="!store.hasInterval" class="warning">部分对象样本不足：仅展示趋势，不承诺数值。</p>
        <div class="toolbar">
          <button class="button ghost" :disabled="store.loading" @click="recalc">按快照复算</button>
          <router-link class="button ghost" to="/alerts">查看预警清单</router-link>
        </div>
        <ForecastTable :results="store.ranking" :label="store.label" />
      </div>
    </template>
    <EmptyState
      v-else-if="!store.loading"
      title="还没有预测快照"
      description="在上方填写对象、区域与预测年限，发起一次预测；样本不足时只给趋势参考。"
    />
  </section>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import ForecastTable from '../components/ForecastTable.vue'
import EmptyState from '../components/EmptyState.vue'
import { useForecastStore } from '../stores/forecast'
import type { ForecastPublishRequest } from '../types/api'

const store = useForecastStore()
const snapshotId = ref<number>(1)
const pending = ref(false)

const form = reactive<ForecastPublishRequest>({
  entityType: 'SKILL',
  entityId: 1,
  regionCode: '江苏/南京',
  horizonYears: 1,
  modelCode: 'LINEAR',
  modelVersion: 'v1',
  dataCutoff: '',
  operatorId: 0
})

function askConfirm(): void {
  pending.value = true
}

async function confirmPublish(): Promise<void> {
  const ok = await store.publish({ ...form })
  if (ok) {
    pending.value = false
  }
}

function loadById(): void {
  void store.load(snapshotId.value)
}

function recalc(): void {
  if (store.snapshot) {
    void store.recalc(store.snapshot.snapshotId)
  }
}
</script>
