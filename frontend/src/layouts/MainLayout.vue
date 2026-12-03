<template>
  <div class="layout">
    <aside class="sidebar">
      <router-link class="brand" to="/">
        <span class="brand-dot" aria-hidden="true"></span>
        <span class="brand-copy">
          <strong>产业人才数据平台</strong>
          <small>长三角 · 软件与信息技术</small>
        </span>
      </router-link>
      <nav>
        <router-link
          v-for="item in visibleMenus"
          :key="item.menu"
          :to="item.path"
          class="nav-item"
        >{{ item.label }}</router-link>
      </nav>
    </aside>
    <div class="main">
      <header class="topbar">
        <span class="page-title">{{ pageTitle }}</span>
        <span class="user">
          {{ auth.user?.displayName || auth.user?.username }}
          <span class="roles">{{ auth.roles.join(' / ') }}</span>
          <button class="link" @click="logout">退出</button>
        </span>
      </header>
      <main class="content"><router-view /></main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const ALL_MENUS = [
  { menu: 'dashboard', path: '/', label: '总览看板' },
  { menu: 'sources', path: '/sources', label: '数据来源' },
  { menu: 'imports', path: '/imports', label: '导入管理' },
  { menu: 'masterdata', path: '/masterdata', label: '主数据' },
  { menu: 'reviews', path: '/reviews', label: '待复核' },
  { menu: 'skills', path: '/skills', label: '技能复核' },
  { menu: 'analysis', path: '/analysis', label: '热度分析' },
  { menu: 'audit', path: '/audit', label: '审计日志' },
  { menu: 'forecast', path: '/forecast', label: '人才需求预测' },
  { menu: 'alerts', path: '/alerts', label: '预警清单' }
]

/** 只渲染当前角色可进入的入口；直接输入 URL 由路由守卫拦截。 */
const visibleMenus = computed(() => ALL_MENUS.filter((item) => auth.canSee(item.menu)))
const pageTitle = computed(() => (route.meta.title as string | undefined) ?? '')

function logout(): void {
  auth.logout()
  router.push('/login')
}
</script>

<style scoped>
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 8px 18px;
  color: inherit;
  text-decoration: none;
}

.brand-dot {
  width: 10px;
  height: 10px;
  border-radius: 3px;
  background: linear-gradient(135deg, #38bdf8, #1d4ed8);
  box-shadow: 0 0 0 4px rgba(56, 189, 248, 0.12);
}

.brand-copy {
  display: flex;
  flex-direction: column;
  line-height: 1.35;
}

.brand-copy strong {
  font-size: 15px;
  letter-spacing: 0.04em;
}

.brand-copy small {
  color: var(--muted);
  font-size: 11px;
}
</style>
