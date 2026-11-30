<template>
  <main class="page page-narrow">
    <h1>登录</h1>
    <p class="subtitle">三员分立：系统管理员 / 安全管理员 / 审计员；业务角色见 spec.md §4。</p>

    <form class="login-form" @submit.prevent="submit">
      <label>
        用户名
        <input v-model="username" autocomplete="username" required />
      </label>
      <label>
        密码
        <input v-model="password" type="password" autocomplete="current-password" required />
      </label>
      <button type="submit" :disabled="submitting">{{ submitting ? '登录中…' : '登录' }}</button>
      <p v-if="error" class="error">{{ error }}</p>
    </form>
  </main>
</template>

<script setup lang="ts">
import { ref } from 'vue'

const username = ref('')
const password = ref('')
const submitting = ref(false)
const error = ref('')

async function submit(): Promise<void> {
  submitting.value = true
  error.value = ''
  try {
    // 登录接口在 Phase 2 接入（/api/v1/auth/login）；当前明确提示未实现，避免静默失败。
    error.value = '登录接口尚未实现（Phase 2 接入 /api/v1/auth/login）'
  } finally {
    submitting.value = false
  }
}
</script>
