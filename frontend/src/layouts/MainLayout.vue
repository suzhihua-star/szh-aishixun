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

      <nav class="nav-block" aria-label="主导航">
        <div v-for="group in visibleGroups" :key="group.label" class="nav-group">
          <p class="nav-label">{{ group.label }}</p>
          <router-link
            v-for="item in group.items"
            :key="item.menu"
            :to="item.path"
            class="nav-item"
            :class="{ active: isMenuActive(item.path) }"
          >
            <span class="nav-dot" aria-hidden="true"></span>
            <span>{{ item.label }}</span>
          </router-link>
        </div>
      </nav>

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

const MENU_ITEMS = [
  { menu: 'dashboard', path: '/', label: '总览看板' },
  { menu: 'sources', path: '/sources', label: '数据来源' },
  { menu: 'imports', path: '/imports', label: '导入管理' },
  { menu: 'masterdata', path: '/masterdata', label: '主数据' },
  { menu: 'reviews', path: '/reviews', label: '待复核' },
  { menu: 'skills', path: '/skills', label: '技能复核' },
  { menu: 'analysis', path: '/analysis', label: '热度分析' },
  { menu: 'courses', path: '/courses', label: '课程覆盖' },
  { menu: 'knowledge', path: '/knowledge-points', label: '知识点' },
  { menu: 'cases', path: '/cases', label: '案例资源' },
  { menu: 'proposals', path: '/proposals', label: '年度建议' },
  { menu: 'audit', path: '/audit', label: '审计日志' },
  { menu: 'users', path: '/system/users', label: '用户与角色' },
  { menu: 'forecast', path: '/forecast', label: '人才需求预测' },
  { menu: 'alerts', path: '/alerts', label: '预警清单' }
]

/** 导航按「看 → 管 → 用」分组，避免 14 个入口同权重平铺。 */
const NAV_GROUPS: Array<{ label: string; menus: string[] }> = [
  { label: '工作台', menus: ['dashboard'] },
  { label: '数据底座', menus: ['sources', 'imports', 'masterdata', 'reviews', 'skills'] },
  { label: '分析预测', menus: ['analysis', 'forecast', 'alerts'] },
  { label: '教学资源', menus: ['courses', 'knowledge', 'cases', 'proposals'] },
  { label: '系统治理', menus: ['audit', 'users'] }
]

/** 只渲染当前角色可进入的入口；直接输入 URL 由路由守卫拦截。 */
const visibleMenus = computed(() => MENU_ITEMS.filter((item) => auth.canSee(item.menu)))
const visibleGroups = computed(() =>
  NAV_GROUPS.map((group) => ({
    label: group.label,
    items: group.menus
      .map((menu) => visibleMenus.value.find((item) => item.menu === menu))
      .filter((item): item is (typeof MENU_ITEMS)[number] => Boolean(item))
  })).filter((group) => group.items.length > 0)
)
const paletteItems = computed(() => visibleMenus.value.map(({ label, path }) => ({ label, path })))
const pageTitle = computed(() => (route.meta.title as string | undefined) ?? '工作台')
/** 菜单高亮：根路径只认完全匹配，其余支持详情页前缀（如 /imports/12）。 */
function isMenuActive(path: string): boolean {
  return path === '/'
    ? route.path === '/'
    : route.path === path || route.path.startsWith(`${path}/`)
}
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
