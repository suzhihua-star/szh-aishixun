<template>
  <main class="page">
    <section class="hero">
      <span class="kicker">数据底座 · 技能分析 · 需求预测</span>
      <h1>把公开招聘数据，连成一条可回溯的证据链</h1>
      <p>
        13,464 条智联招聘 2024 公开岗位样本已经入库：每条记录都带来源、批次与操作人，
        统计口径可回溯到具体批次，预测结果可复算。
      </p>

      <div class="hero-stats">
        <router-link class="hero-stat" to="/masterdata">
          <span>招聘记录</span>
          <strong>13,464</strong>
          <small>智联招聘 2024 公开岗位样本</small>
        </router-link>
        <router-link class="hero-stat" to="/masterdata">
          <span>覆盖企业</span>
          <strong>1,931</strong>
          <small>按企业名称去重</small>
        </router-link>
        <router-link class="hero-stat" to="/analysis">
          <span>覆盖城市</span>
          <strong>270</strong>
          <small>以长三角为主，可回溯到批次</small>
        </router-link>
      </div>
    </section>

    <section class="section">
      <div class="section-head">
        <h2>从哪里开始</h2>
        <span class="muted">按顺序走一遍，就是一条完整的业务闭环</span>
      </div>

      <div class="steps">
        <router-link class="step-card" to="/sources">
          <span class="step-no">1</span>
          <h3>确认数据来源</h3>
          <p>未授权来源整批拒绝入库；每条来源登记授权方式与合规说明。</p>
        </router-link>
        <router-link class="step-card" to="/imports">
          <span class="step-no">2</span>
          <h3>导入岗位数据</h3>
          <p>上传 CSV，逐行校验后整批入库，重复文件按指纹幂等返回既有批次。</p>
        </router-link>
        <router-link class="step-card" to="/skills">
          <span class="step-no">3</span>
          <h3>复核技能抽取</h3>
          <p>关键字段人工复核后才进入统计；低风险字段按置信度自动生效。</p>
        </router-link>
        <router-link class="step-card" to="/analysis">
          <span class="step-no">4</span>
          <h3>查看热度与关联</h3>
          <p>按区域与时间窗查看技能热度、趋势与关联网络，每个数值可回到批次。</p>
        </router-link>
        <router-link class="step-card" to="/forecast">
          <span class="step-no">5</span>
          <h3>发布需求预测</h3>
          <p>发布预测快照，查看数值区间、预警清单与复算结果。</p>
        </router-link>
      </div>
    </section>

    <section class="section">
      <div class="section-head">
        <h2>口径与边界</h2>
      </div>
      <div class="card">
        <p class="muted" style="margin: 0">
          看板统计当前为首期样本规模（智联招聘 2024，2024-03-28～09-29）；接入新的导入批次后，
          由统计快照接口刷新。预测按 1–2 年、不补造数据，样本不足时只给趋势并标注「仅供参考」。
          个人简历、联系方式等个人信息不落库、不展示。
        </p>
      </div>
    </section>
  </main>
</template>

<script setup lang="ts">
// 看板负责导航与口径说明，真实数值由统计快照接口提供（T053 分析页）。
</script>

<style scoped>
.section {
  margin-top: 30px;
}

.section-head {
  margin-bottom: 14px;
}
</style>
