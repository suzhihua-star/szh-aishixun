<template>
  <div class="layout">
    <aside class="sidebar">
      <router-link class="brand" to="/">
        <span class="brand-mark" aria-hidden="true">产</span>
        <span class="brand-copy">
          <strong>产业人才数据平台</strong>
          <small>DATA · TALENT · FORECAST</small>
        </span>
      </router-link>

      <div class="nav-block">
        <p class="nav-label">工作台</p>
        <nav aria-label="主导航">
          <router-link
            v-for="item in visibleMenus"
            :key="item.menu"
            :to="item.path"
            class="nav-item"
          >
            <span class="nav-dot" aria-hidden="true"></span>
            <span>{{ item.label }}</span>
          </router-link>
        </nav>
      </div>

      <div class="sidebar-foot">
        <div class="user-line">
          <span class="user-avatar" aria-hidden="true">{{ initial }}</span>
          <div>
            <div class="user-name">{{ displayName }}</div>
            <span class="user-role">{{ roleLabel }}</span>
          </div>
        </div>
        <button class="logout-btn" type="button" @click="logout">退出登录</button>
      </div>
    </aside>

    <div class="main">
      <header class="topbar">
        <div class="crumb">
          <span>工作台</span>
          <span class="crumb-sep" aria-hidden="true">/</span>
          <strong>{{ pageTitle }}</strong>
        </div>
        <div class="topbar-actions">
          <button class="jump-btn" type="button" @click="paletteOpen = true">
            <span class="jump-icon" aria-hidden="true">⌘</span>
            <span>快速跳转</span>
            <span class="jump-key">K</span>
          </button>
          <span class="env-chip">本地演示环境</span>
        </div>
      </header>
      <main class="content">
        <router-view v-slot="{ Component }">
          <Transition name="page" mode="out-in">
            <component :is="Component" :key="route.path" />
          </Transition>
        </router-view>
      </main>
    </div>

    <CommandPalette :open="paletteOpen" :items="paletteItems" @close="paletteOpen = false" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import CommandPalette from '../components/CommandPalette.vue'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const paletteOpen = ref(false)

const ALL_MENUS = [
  { menu: 'dashboard', path: '/', label: '总览看板' },
  { menu: 'sources', path: '/sources', label: '数据来源' },
  { menu: 'imports', path: '/imports', label: '导入管理' },
  { menu: 'masterdata', path: '/masterdata', label: '主数据' },
  { menu: 'reviews', path: '/reviews', label: '待复核' },
  { menu: 'skills', path: '/skills', label: '技能复核' },
  { menu: 'analysis', path: '/analysis', label: '热度分析' },
  { menu: 'courses', path: '/courses', label: '课程覆盖' },
  { menu: 'cases', path: '/cases', label: '案例资源' },
  { menu: 'proposals', path: '/proposals', label: '年度建议' },
  { menu: 'audit', path: '/audit', label: '审计日志' },
  { menu: 'users', path: '/system/users', label: '用户与角色' },
  { menu: 'forecast', path: '/forecast', label: '人才需求预测' },
  { menu: 'alerts', path: '/alerts', label: '预警清单' }
]

/** 只渲染当前角色可进入的入口；直接输入 URL 由路由守卫拦截。 */
const visibleMenus = computed(() => ALL_MENUS.filter((item) => auth.canSee(item.menu)))
const paletteItems = computed(() => visibleMenus.value.map(({ label, path }) => ({ label, path })))
const pageTitle = computed(() => (route.meta.title as string | undefined) ?? '工作台')
const displayName = computed(() => auth.user?.displayName || auth.user?.username || '未登录')
const roleLabel = computed(() => auth.roles[0] ?? '—')
const initial = computed(() => displayName.value.slice(0, 1).toUpperCase())

function logout(): void {
  auth.logout()
  router.push('/login')
}

function onKeydown(event: KeyboardEvent): void {
  const meta = event.metaKey || event.ctrlKey
  if (meta && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    paletteOpen.value = !paletteOpen.value
  }
  if (event.key === 'Escape') paletteOpen.value = false
}

onMounted(() => window.addEventListener('keydown', onKeydown))
onUnmounted(() => window.removeEventListener('keydown', onKeydown))
</script>
