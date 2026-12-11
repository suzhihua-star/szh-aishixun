<template>
  <section class="page">
    <div class="page-head">
      <div>
        <h2>用户与角色</h2>
        <p class="muted">只有系统管理员与安全管理员可以调整角色；每次变更写入审计（AC-21）。</p>
      </div>
      <div class="toolbar">
        <button
          v-if="isSystemAdmin"
          class="button"
          type="button"
          :disabled="store.loading"
          @click="createOpen = true"
        >
          新增账号
        </button>
        <button class="button button-ghost" type="button" :disabled="store.loading" @click="store.load()">
          刷新
        </button>
      </div>
    </div>

    <p v-if="store.error" class="error">{{ store.error }}</p>
    <p v-if="store.notice" class="notice"><strong>操作成功</strong><span>{{ store.notice }}</span></p>

    <div class="grid-2">
      <div class="card">
        <h3>账号（{{ store.users.length }}）</h3>
        <table class="table">
          <thead><tr><th>账号</th><th>姓名</th><th>角色</th><th>状态</th></tr></thead>
          <tbody>
            <tr v-for="user in store.users" :key="user.id" :class="{ selected: user.id === store.selectedId }"
              @click="store.select(user.id)">
              <td class="mono">{{ user.username }}</td>
              <td>{{ user.displayName }}</td>
              <td>
                <span v-for="role in user.roles" :key="role" class="badge">{{ role }}</span>
                <span v-if="!user.roles.length" class="muted">无角色</span>
              </td>
              <td>
                <span class="badge" :class="{ 'badge-muted': user.status !== 'ACTIVE' }">
                  {{ statusLabel(user.status) }}
                </span>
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
          <p v-if="store.selected.status !== 'ACTIVE'" class="muted">
            该账号已停用，角色已全部收回；如需恢复请让系统管理员重新启用。
          </p>
          <div class="checkbox-list">
            <label v-for="role in store.roles" :key="role.id" class="checkbox">
              <input
                v-model="draft"
                type="checkbox"
                :value="role.roleCode"
                :disabled="store.selected.status !== 'ACTIVE'"
              />
              <span>
                <strong>{{ role.roleName }}</strong>
                <em class="mono">{{ role.roleCode }}</em>
                <small class="muted">{{ role.permissionCount }} 项权限</small>
              </span>
            </label>
          </div>
          <p v-if="store.selected.status === 'ACTIVE' && !draft.length" class="muted">
            未勾选任何角色：保存后该账号将无法进入业务页面。
          </p>
          <div class="toolbar">
            <button
              class="button"
              type="button"
              :disabled="store.saving || store.selected.status !== 'ACTIVE'"
              @click="save"
            >
              {{ store.saving ? '保存中…' : '保存角色' }}
            </button>
            <button
              class="button button-ghost"
              type="button"
              :disabled="store.selected.status !== 'ACTIVE'"
              @click="reset"
            >
              还原
            </button>
            <button
              v-if="isSystemAdmin && store.selected.status === 'ACTIVE'"
              class="button button-danger"
              type="button"
              :disabled="store.deleting || store.selected.id === currentUserId"
              :title="store.selected.id === currentUserId ? '不能停用当前登录账号' : '停用后账号无法登录，角色全部收回'"
              @click="removeSelected"
            >
              {{ store.deleting ? '停用中…' : '停用账号' }}
            </button>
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

    <CreateUserDialog
      :open="createOpen"
      :roles="store.roles"
      :submitting="store.creating"
      @close="createOpen = false"
      @submit="createUser"
    />
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import CreateUserDialog from '../components/CreateUserDialog.vue'
import { useAuthStore } from '../stores/auth'
import { useUserAdminStore } from '../stores/userAdmin'
import type { CreateUserRequest } from '../types/api'

const store = useUserAdminStore()
const auth = useAuthStore()
const draft = ref<string[]>([])
const createOpen = ref(false)

const isSystemAdmin = computed(() => auth.roles.includes('SYSTEM_ADMIN'))
const currentUserId = computed(() => auth.user?.userId ?? null)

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

function statusLabel(status: string): string {
  if (status === 'ACTIVE') return '启用'
  if (status === 'LOCKED') return '锁定'
  if (status === 'DISABLED') return '停用'
  return status
}

function reset(): void {
  draft.value = [...(store.selected?.roles ?? [])]
}

async function save(): Promise<void> {
  await store.saveRoles(draft.value)
  draft.value = [...(store.selected?.roles ?? [])]
}

async function createUser(payload: CreateUserRequest): Promise<void> {
  const ok = await store.createUser(payload)
  if (ok) {
    createOpen.value = false
  }
}

async function removeSelected(): Promise<void> {
  const target = store.selected
  if (!target) {
    return
  }
  const confirmed = window.confirm(
    `确认停用账号「${target.username}」？停用后该账号无法登录，角色全部收回，历史审计保留。`
  )
  if (!confirmed) {
    return
  }
  await store.deleteUser(target.id)
  draft.value = [...(store.selected?.roles ?? [])]
}

store.load()
</script>
