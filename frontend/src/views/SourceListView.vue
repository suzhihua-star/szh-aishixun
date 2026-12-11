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
    <p v-if="notice" class="muted">{{ notice }}</p>
    <p v-if="store.loading" class="muted">加载中…</p>
    <p v-else-if="store.items.length === 0" class="muted">暂无来源，先登记并完成授权。</p>

    <table v-else class="table">
      <thead><tr><th>编码</th><th>名称</th><th>类型</th><th>授权</th><th>状态</th></tr></thead>
      <tbody>
        <template v-for="item in store.items" :key="item.id">
          <tr>
            <td>{{ item.code }}</td>
            <td>{{ item.name }}</td>
            <td>{{ item.type }}</td>
            <td>
              <span v-if="item.authorized">已授权</span>
              <template v-else>
                <span class="muted">未授权</span>
                <button
                  v-if="canAuthorize"
                  type="button"
                  class="link"
                  @click="startAuthorize(item)"
                >授权</button>
              </template>
            </td>
            <td>{{ item.status }}</td>
          </tr>
          <tr v-if="authorizingId === item.id" class="auth-row">
            <td colspan="5">
              <form class="auth-form" @submit.prevent="confirmAuthorize">
                <label>授权依据
                  <input
                    v-model="docRef"
                    placeholder="文件号、链接或会议纪要（可留空）"
                  />
                </label>
                <button class="button" :disabled="busy">确认授权</button>
                <button type="button" class="button ghost" :disabled="busy" @click="cancelAuthorize">取消</button>
              </form>
              <p class="muted">授权后该来源可参与导入；系统会记录授权人和授权日期。</p>
            </td>
          </tr>
        </template>
      </tbody>
    </table>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useAuthStore } from '../stores/auth'
import { useSourceStore } from '../stores/source'
import type { SourceView } from '../types/api'
import { canAuthorizeSource } from '../utils/permissions'

const store = useSourceStore()
const auth = useAuthStore()
const showForm = ref(false)
const form = reactive({ code: '', name: '', type: 'PLATFORM_PUBLIC', complianceNote: '' })
const authorizingId = ref<number | null>(null)
const docRef = ref('')
const busy = ref(false)
const notice = ref('')

const canAuthorize = computed(() => canAuthorizeSource(auth.roles))

onMounted(() => store.fetchAll())

async function create(): Promise<void> {
  const ok = await store.create({ ...form })
  if (ok) {
    showForm.value = false
    form.code = ''
    form.name = ''
  }
}

function startAuthorize(item: SourceView): void {
  authorizingId.value = item.id
  docRef.value = ''
  notice.value = ''
  store.error = null
}

function cancelAuthorize(): void {
  authorizingId.value = null
  docRef.value = ''
}

async function confirmAuthorize(): Promise<void> {
  if (authorizingId.value === null) {
    return
  }
  const target = store.items.find((item) => item.id === authorizingId.value)
  busy.value = true
  const ok = await store.authorize(authorizingId.value, docRef.value.trim())
  busy.value = false
  if (ok) {
    notice.value = `已授权：${target?.name ?? ''}`
    cancelAuthorize()
  }
}
</script>

<style scoped>
.auth-row td {
  background: #f8fafc;
}

.auth-form {
  display: flex;
  align-items: flex-end;
  gap: 12px;
  flex-wrap: wrap;
  margin: 0;
}

.auth-form label {
  flex: 1;
  min-width: 280px;
}

.auth-form input {
  width: 100%;
}
</style>
