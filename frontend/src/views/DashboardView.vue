<template>
  <main class="page">
    <header class="page-header">
      <h1>产业数据库与人才需求预测系统</h1>
      <p class="subtitle">长三角软件和信息技术服务业 · 总览看板</p>
    </header>

    <section class="stats">
      <article class="stat-card">
        <span class="stat-label">入库企业</span>
        <strong class="stat-value">—</strong>
        <span class="stat-hint">Phase 5 接入 /api/v1/stats 后展示</span>
      </article>
      <article class="stat-card">
        <span class="stat-label">招聘需求</span>
        <strong class="stat-value">—</strong>
        <span class="stat-hint">首期智联数据集 13,464 条</span>
      </article>
      <article class="stat-card">
        <span class="stat-label">技能标签</span>
        <strong class="stat-value">—</strong>
        <span class="stat-hint">抽取与归一后统计</span>
      </article>
    </section>

    <p class="note">
      当前为 T009 脚手架占位页：路由、Axios 客户端与构建链已就绪，业务页面在后续任务中替换。
    </p>
  </main>
</template>

<script setup lang="ts">
// 占位视图：只验证路由可达与构建链，不引入 ECharts 与接口调用。
</script>
