<template>
  <div class="center-page">
    <form class="card" @submit.prevent="submit">
      <h1>登录</h1>
      <p class="muted">使用系统账号登录；角色决定可见入口。</p>
      <label>用户名<input v-model="username" autocomplete="username" required /></label>
      <label>口令<input v-model="password" type="password" autocomplete="current-password" required /></label>
      <p v-if="auth.error" class="error">{{ auth.error }}</p>
      <button class="button" :disabled="auth.loading">{{ auth.loading ? '登录中…' : '登录' }}</button>
    </form>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
const username = ref('')
const password = ref('')

async function submit(): Promise<void> {
  const ok = await auth.login(username.value, password.value)
  if (ok) {
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    router.push(redirect)
  }
}
</script>
