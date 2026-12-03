<template>
  <main class="page">
    <header class="page-header">
      <h1>总览看板</h1>
      <p class="subtitle">长三角软件与信息技术产业 · 数据底座、技能分析与需求预测</p>
    </header>

    <section class="stats">
      <router-link class="stat-card" to="/masterdata">
        <span class="stat-label">招聘记录</span>
        <strong class="stat-value">13,464</strong>
        <span class="stat-hint">智联招聘 2024 公开岗位样本</span>
      </router-link>
      <router-link class="stat-card" to="/masterdata">
        <span class="stat-label">覆盖企业</span>
        <strong class="stat-value">1,931</strong>
        <span class="stat-hint">按企业名称去重</span>
      </router-link>
      <router-link class="stat-card" to="/analysis">
        <span class="stat-label">覆盖城市</span>
        <strong class="stat-value">270</strong>
        <span class="stat-hint">以长三角为主，可回溯到批次</span>
      </router-link>
    </section>

    <section class="flow">
      <h2>从哪里开始</h2>
      <ol>
        <li>
          <router-link to="/sources">数据来源</router-link>
          <span>确认来源已授权；未授权的数据整批拒绝入库。</span>
        </li>
        <li>
          <router-link to="/imports">导入管理</router-link>
          <span>上传岗位 CSV，生成批次并查看每一行的追溯信息。</span>
        </li>
        <li>
          <router-link to="/skills">技能复核</router-link>
          <span>关键字段人工复核后才进入统计，低风险字段按置信度自动生效。</span>
        </li>
        <li>
          <router-link to="/analysis">热度分析</router-link>
          <span>按区域与时间窗查看技能热度、趋势与关联网络。</span>
        </li>
        <li>
          <router-link to="/forecast">需求预测</router-link>
          <span>发布预测快照，查看数值区间、预警与复算结果。</span>
        </li>
      </ol>
    </section>

    <p class="note">
      看板统计当前展示首期样本规模；接入新的导入批次后由统计快照接口刷新。
    </p>
  </main>
</template>

<script setup lang="ts">
// 看板只做导航与口径说明，真实数值由统计快照接口提供（T053 已完成分析页）。
</script>

<style scoped>
.stats {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 16px;
  margin: 24px 0 32px;
}

.stat-card {
  display: block;
  padding: 20px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: #fff;
  color: inherit;
  text-decoration: none;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.stat-card:hover {
  border-color: #b9cdf0;
  box-shadow: 0 8px 22px rgba(23, 78, 133, 0.08);
}

.stat-label {
  display: block;
  color: var(--muted);
  font-size: 13px;
}

.stat-value {
  display: block;
  margin: 6px 0 4px;
  font-size: 28px;
  letter-spacing: 0.02em;
}

.stat-hint {
  color: var(--muted);
  font-size: 12px;
}

.flow {
  margin-bottom: 28px;
}

.flow h2 {
  margin: 0 0 12px;
  font-size: 18px;
}

.flow ol {
  margin: 0;
  padding-left: 20px;
}

.flow li {
  margin-bottom: 10px;
  line-height: 1.8;
}

.flow li span {
  color: var(--muted);
  margin-left: 8px;
}

.note {
  color: var(--muted);
  font-size: 13px;
}
</style>
