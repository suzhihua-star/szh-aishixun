import { createRouter, createWebHistory } from 'vue-router'
import { installGuards } from './guards'

/**
 * 页面路由：与 docs/api-contract.md §1 对齐。
 *
 * meta.roles 决定入口可见与访问范围（AC-21）；越权时守卫跳 /403。
 */
export const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/LoginView.vue'),
      meta: { title: '登录', public: true }
    },
    {
      path: '/',
      component: () => import('@/layouts/MainLayout.vue'),
      children: [
        {
          path: '',
          name: 'dashboard',
          component: () => import('@/views/DashboardView.vue'),
          meta: { title: '总览看板', menu: 'dashboard' }
        },
        {
          path: 'sources',
          name: 'sources',
          component: () => import('@/views/SourceListView.vue'),
          meta: {
            title: '数据来源',
            menu: 'sources',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'DATA_ANALYST']
          }
        },
        {
          path: 'imports',
          name: 'imports',
          component: () => import('@/views/ImportListView.vue'),
          meta: {
            title: '导入管理',
            menu: 'imports',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'TEACHER']
          }
        },
        {
          path: 'imports/:id',
          name: 'import-detail',
          component: () => import('@/views/ImportDetailView.vue'),
          meta: {
            title: '导入批次',
            menu: 'imports',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'TEACHER']
          }
        },
        {
          path: 'masterdata',
          name: 'masterdata',
          component: () => import('@/views/MasterDataView.vue'),
          meta: { title: '主数据', menu: 'masterdata' }
        },
        {
          path: 'masterdata/:id',
          name: 'job-detail',
          component: () => import('@/views/JobDetailView.vue'),
          meta: { title: '招聘需求详情', menu: 'masterdata' }
        },
        {
          path: 'reviews',
          name: 'reviews',
          component: () => import('@/views/ReviewListView.vue'),
          meta: {
            title: '待复核',
            menu: 'reviews',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'MAJOR_LEAD']
          }
        },
        {
          path: 'skills',
          name: 'skills',
          component: () => import('@/views/SkillReviewView.vue'),
          meta: {
            title: '技能复核',
            menu: 'skills',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'MAJOR_LEAD', 'TEACHER']
          }
        },
        {
          path: 'audit',
          name: 'audit',
          component: () => import('@/views/AuditView.vue'),
          meta: {
            title: '审计日志',
            menu: 'audit',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'AUDITOR']
          }
        },
        {
          path: 'system/users',
          name: 'users',
          component: () => import('@/views/UserRoleView.vue'),
          meta: {
            title: '用户与角色',
            menu: 'users',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN']
          }
        },
        {
          path: 'analysis',
          name: 'analysis',
          component: () => import('@/views/AnalysisView.vue'),
          meta: {
            title: '热度与关联分析',
            menu: 'analysis',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'DATA_ANALYST', 'MAJOR_LEAD', 'TEACHER']
          }
        },
        {
          path: 'courses',
          name: 'courses',
          component: () => import('@/views/CourseCoverageView.vue'),
          meta: {
            title: '课程覆盖',
            menu: 'courses',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'MAJOR_LEAD', 'TEACHER', 'DATA_ANALYST']
          }
        },
        {
          path: 'knowledge-points',
          name: 'knowledge-points',
          component: () => import('@/views/KnowledgePointView.vue'),
          meta: {
            title: '知识点',
            menu: 'knowledge',
            roles: ['SYSTEM_ADMIN', 'MAJOR_LEAD', 'TEACHER', 'DATA_ANALYST', 'AUDITOR']
          }
        },
        {
          path: 'cases',
          name: 'cases',
          component: () => import('@/views/CaseResourceView.vue'),
          meta: {
            title: '案例资源',
            menu: 'cases',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'MAJOR_LEAD', 'TEACHER', 'DATA_ANALYST']
          }
        },        {
          path: 'proposals',
          name: 'proposals',
          component: () => import('@/views/ProposalListView.vue'),
          meta: {
            title: '年度建议',
            menu: 'proposals',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'MAJOR_LEAD', 'TEACHER']
          }
        },
        {
          path: 'proposals/:id',
          name: 'proposal-detail',
          component: () => import('@/views/ProposalDetailView.vue'),
          meta: {
            title: '建议详情',
            menu: 'proposals',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'MAJOR_LEAD', 'TEACHER']
          }
        },        {
          path: 'alerts',
          name: 'alerts',
          component: () => import('@/views/AlertListView.vue'),
          meta: {
            title: '预警清单',
            menu: 'alerts',
            roles: ['SYSTEM_ADMIN', 'SAFETY_ADMIN', 'DATA_ANALYST', 'MAJOR_LEAD', 'TEACHER']
          }
        },
        {
          path: 'forecast',
          name: 'forecast',
          component: () => import('@/views/ForecastView.vue'),
          meta: { title: '人才需求预测', menu: 'forecast' }
        }
      ]
    },
    {
      // 兼容旧链接与外部跳转：看板就是根路径。
      path: '/dashboard',
      redirect: '/'
    },
    {
      path: '/403',
      name: 'forbidden',
      component: () => import('@/views/ForbiddenView.vue'),
      meta: { title: '无权访问' }
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: () => import('@/views/NotFoundView.vue'),
      meta: { title: '页面不存在', public: true }
    }
  ],
  scrollBehavior: () => ({ top: 0 })
})

installGuards(router)
