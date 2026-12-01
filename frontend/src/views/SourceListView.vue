<template>
  <section>
    <header class="section-head">
      <h2>数据来源</h2>
      <button class="button" @click="showForm = !showForm">登记来源</button>
    </header>

    <form v-if="showForm" class="card" @submit.prevent="create">
      <label>编码<input v-model="form.code" required placeholder="ZL2024" /></label>
      <label>名称<input v-model="form.name" required placeholder="智联招聘（公开信息）" /></label>
      <label>类型
        <select v-model="form.type">
          <option value="PLATFORM_PUBLIC">招聘平台公开信息</option>
          <option value="GOV_STAT">政府公开统计</option>
          <option value="INDUSTRY_REPORT">行业资料</option>
          <option value="PURCHASED">采购人资料</option>
        </select>
      </label>
      <label>合规说明<input v-model="form.complianceNote" placeholder="公开信息使用范围" /></label>
      <button class="button">提交</button>
    </form>

    <p v-if="store.error" class="error">{{ store.error }}</p>
    <p v-if="store.loading" class="muted">加载中…</p>
    <p v-else-if="store.items.length === 0" class="muted">暂无来源，先登记并完成授权。</p>

    <table v-else class="table">
      <thead><tr><th>编码</th><th>名称</th><th>类型</th><th>授权</th><th>状态</th></tr></thead>
      <tbody>
        <tr v-for="item in store.items" :key="item.id">
          <td>{{ item.code }}</td>
          <td>{{ item.name }}</td>
          <td>{{ item.type }}</td>
          <td>{{ item.authorized ? '已授权' : '未授权' }}</td>
          <td>{{ item.status }}</td>
        </tr>
      </tbody>
    </table>
  </section>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useSourceStore } from '../stores/source'

const store = useSourceStore()
const showForm = ref(false)
const form = reactive({ code: '', name: '', type: 'PLATFORM_PUBLIC', complianceNote: '' })

onMounted(() => store.fetchAll())

async function create(): Promise<void> {
  const ok = await store.create({ ...form })
  if (ok) {
    showForm.value = false
    form.code = ''
    form.name = ''
  }
}
</script>
