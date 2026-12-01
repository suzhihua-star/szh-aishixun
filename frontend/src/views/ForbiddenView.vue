<template>
  <div class="center-page">
    <div class="card">
      <h1>无权访问</h1>
      <p>当前账号没有该功能的权限（AC-21：越权访问会被拒绝并记录）。</p>
      <p v-if="from" class="muted">原地址：{{ from }}</p>
      <router-link to="/" class="button">返回总览</router-link>
    </div>
  </div>
</template>

<script setup lang="ts">
import { useRoute } from 'vue-router'

const route = useRoute()
const from = typeof route.query.from === 'string' ? route.query.from : ''
</script>
