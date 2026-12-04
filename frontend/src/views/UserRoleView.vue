<template>
  <section class="page">
    <div class="page-head">
      <div>
        <h2>用户与角色</h2>
        <p class="muted">只有系统管理员与安全管理员可以调整角色；每次变更写入审计（AC-21）。</p>
      </div>
      <button class="button button-ghost" type="button" :disabled="store.loading" @click="store.load()">
        刷新
      </button>
    </div>

    <p v-if="store.error" class="error">{{ store.error }}</p>
    <p v-if="store.notice" class="notice"><strong>已保存</strong><span>{{ store.notice }}</span></p>

    <div class="grid-2">
      <div class="card">
        <h3>账号（{{ store.users.length }}）</h3>
        <table class="table">
          <thead><tr><th>账号</th><th>姓名</th><th>角色</th></tr></thead>
          <tbody>
            <tr v-for="user in store.users" :key="user.id" :class="{ selected: user.id === store.selectedId }"
              @click="store.select(user.id)">
              <td class="mono">{{ user.username }}</td>
              <td>{{ user.displayName }}</td>
              <td>
                <span v-for="role in user.roles" :key="role" class="badge">{{ role }}</span>
                <span v-if="!user.roles.length" class="muted">无角色</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="card">
        <h3>角色分配</h3>
        <template v-if="store.selected">
          <p class="muted">
            <strong>{{ store.selected.displayName }}</strong>（{{ store.selected.username }}）
            · 最近登录 {{ formatTime(store.selected.lastLoginAt) }}
          </p>
          <div class="checkbox-list">
            <label v-for="role in store.roles" :key="role.id" class="checkbox">
              <input v-model="draft" type="checkbox" :value="role.roleCode" />
              <span>
                <strong>{{ role.roleName }}</strong>
                <em class="mono">{{ role.roleCode }}</em>
                <small class="muted">{{ role.permissionCount }} 项权限</small>
              </span>
            </label>
          </div>
          <p v-if="!draft.length" class="muted">未勾选任何角色：保存后该账号将无法进入业务页面。</p>
          <div class="toolbar">
            <button class="button" type="button" :disabled="store.saving" @click="save">
              {{ store.saving ? '保存中…' : '保存角色' }}
            </button>
            <button class="button button-ghost" type="button" @click="reset">还原</button>
          </div>
        </template>
        <p v-else class="muted">先从左侧选择一个账号。</p>
      </div>
    </div>

    <div class="card">
      <h3>角色权限一览</h3>
      <table class="table">
        <thead><tr><th>编码</th><th>名称</th><th>类型</th><th>权限数</th><th>说明</th></tr></thead>
        <tbody>
          <tr v-for="role in store.roles" :key="role.id">
            <td class="mono">{{ role.roleCode }}</td>
            <td>{{ role.roleName }}</td>
            <td><span class="badge">{{ role.roleType }}</span></td>
            <td>{{ role.permissionCount }}</td>
            <td class="muted">{{ role.description }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { useUserAdminStore } from '../stores/userAdmin'

const store = useUserAdminStore()
const draft = ref<string[]>([])

watch(
  () => store.selectedId,
  () => {
    draft.value = [...(store.selected?.roles ?? [])]
  },
  { immediate: true }
)

function formatTime(value: string | null): string {
  if (!value) return '从未登录'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { hour12: false })
}

function reset(): void {
  draft.value = [...(store.selected?.roles ?? [])]
}

async function save(): Promise<void> {
  await store.saveRoles(draft.value)
  draft.value = [...(store.selected?.roles ?? [])]
}

store.load()
</script>
