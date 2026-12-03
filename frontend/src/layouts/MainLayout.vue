<template>
  <div class="layout">
    <aside class="sidebar">
      <div class="brand">产业数据库</div>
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
