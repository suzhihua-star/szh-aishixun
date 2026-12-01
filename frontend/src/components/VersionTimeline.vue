<template>
  <ol class="timeline">
    <li v-for="(item, index) in versions" :key="item.versionNo" :class="{ current: index === 0 }">
      <div class="timeline-head">
        <strong>v{{ item.versionNo }}</strong>
        <span class="muted">{{ item.changeType }} ｜ {{ item.createdAt }}</span>
        <span v-if="index === 0" class="badge">当前生效</span>
      </div>
      <p v-if="item.changedFields" class="muted">变更字段：{{ item.changedFields }}</p>
      <p class="muted">操作人：{{ item.operatorId ?? '—' }}</p>
    </li>
  </ol>
</template>

<script setup lang="ts">
import type { VersionView } from '../types/api'

defineProps<{ versions: VersionView[] }>()
</script>
